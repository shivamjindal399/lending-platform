package com.lending.auth.method;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.lending.auth.TestFixtures;
import com.lending.auth.lockout.LockoutService;
import com.lending.auth.otp.IssuedOtp;
import com.lending.auth.otp.OtpService;
import com.lending.auth.sms.SmsSendException;
import com.lending.auth.sms.SmsSender;
import com.lending.common.error.ApiException;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class MobileOtpAuthMethodTest {

    private static final ClientInfo CLIENT = new ClientInfo("127.0.0.1", "test", null);

    private final OtpService otpService = mock(OtpService.class);
    private final LockoutService lockoutService = mock(LockoutService.class);
    private final SmsSender smsSender = mock(SmsSender.class);
    private final MobileOtpAuthMethod method =
            new MobileOtpAuthMethod(otpService, lockoutService, smsSender, TestFixtures.properties());

    @ParameterizedTest
    @ValueSource(strings = {"", "12345", "5876543210", "98765432101", "98765abcde"})
    void rejectsInvalidMobile(String mobile) {
        assertThatThrownBy(() -> method.initiate(request(Map.of("mobile", mobile))))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(AuthErrorCode.INVALID_MOBILE));
        verify(otpService, never()).issue(anyString(), anyString(), anyString(), any());
    }

    @Test
    void initiateSendsOtpBySms() {
        when(otpService.issue("MOBILE_OTP", "MOBILE", "9876543210", CLIENT))
                .thenReturn(new IssuedOtp("c1", "123456", Instant.now()));

        InitiateResult result = method.initiate(request(Map.of("mobile", "9876543210")));

        assertThat(result.challengeId()).isEqualTo("c1");
        assertThat(result.resendAfterSeconds()).isEqualTo(30);
        verify(smsSender).send(org.mockito.ArgumentMatchers.eq("9876543210"), contains("123456"));
    }

    @Test
    void smsFailureMarksChallengeAndReturnsError() {
        when(otpService.issue("MOBILE_OTP", "MOBILE", "9876543210", CLIENT))
                .thenReturn(new IssuedOtp("c1", "123456", Instant.now()));
        doThrow(new SmsSendException("down", null)).when(smsSender).send(anyString(), anyString());

        assertThatThrownBy(() -> method.initiate(request(Map.of("mobile", "9876543210"))))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(AuthErrorCode.SMS_SEND_FAILED));
        verify(otpService).markSendFailed("c1", "MOBILE_OTP", "MOBILE", "9876543210");
    }

    @Test
    void verifyRejectsBadOtpFormatBeforeTouchingTheDatabase() {
        assertThatThrownBy(() -> method.verify(request(Map.of("mobile", "9876543210", "otp", "12ab"))))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(AuthErrorCode.INVALID_OTP_FORMAT));
        verify(otpService, never()).verify(anyString(), anyString(), anyString(), anyString(), any());
    }

    @Test
    void verifyReturnsTheMobileIdentity() {
        VerifiedIdentity identity = method.verify(request(Map.of("mobile", "9876543210", "otp", "123456")));

        assertThat(identity).isEqualTo(new VerifiedIdentity("MOBILE", "9876543210"));
        verify(lockoutService).ensureNotLocked("MOBILE_OTP", "MOBILE", "9876543210", CLIENT);
    }

    private static AuthRequest request(Map<String, String> params) {
        return new AuthRequest(params, CLIENT);
    }
}

package com.lending.auth.otp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.lending.auth.TestFixtures;
import com.lending.auth.audit.AuditService;
import com.lending.auth.lockout.LockoutService;
import com.lending.auth.method.AuthErrorCode;
import com.lending.auth.method.ClientInfo;
import com.lending.common.crypto.HmacHasher;
import com.lending.common.error.ApiException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class OtpServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-13T10:00:00Z");
    private static final String TYPE = "MOBILE_OTP";
    private static final String MOBILE = "9876543210";
    private static final ClientInfo CLIENT = new ClientInfo("127.0.0.1", "test", null);

    private final AuthChallengeRepository repository = mock(AuthChallengeRepository.class);
    private final OtpGenerator generator = mock(OtpGenerator.class);
    private final HmacHasher hasher = new HmacHasher(TestFixtures.HMAC_KEY);
    private final LockoutService lockoutService = mock(LockoutService.class);
    private final AuditService auditService = mock(AuditService.class);
    private OtpService otpService;

    @BeforeEach
    void setUp() {
        when(auditService.event(any())).thenReturn(mock(AuditService.Entry.class, RETURNS_SELF));
        when(generator.generate(6)).thenReturn("123456");
        otpService = new OtpService(repository, generator, hasher, lockoutService, auditService,
                TestFixtures.properties(), Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void issueStoresOnlyTheHashAndSupersedesOlderOtps() {
        IssuedOtp issued = otpService.issue(TYPE, "MOBILE", MOBILE, CLIENT);

        ArgumentCaptor<AuthChallenge> saved = ArgumentCaptor.forClass(AuthChallenge.class);
        verify(repository).save(saved.capture());
        verify(repository).supersedePending(TYPE, "MOBILE", MOBILE);
        assertThat(issued.otp()).isEqualTo("123456");
        assertThat(saved.getValue().getSecretHash()).isNotEqualTo("123456").hasSize(64);
        assertThat(saved.getValue().getExpiresAt()).isEqualTo(NOW.plusSeconds(300));
    }

    @Test
    void resendWithinCooldownIsRejected() {
        AuthChallenge recent = challenge(NOW.minusSeconds(10), "123456");
        when(repository.findFirstByAuthTypeAndIdentityTypeAndIdentityValueOrderByCreatedAtDesc(TYPE, "MOBILE", MOBILE))
                .thenReturn(Optional.of(recent));

        assertThatThrownBy(() -> otpService.issue(TYPE, "MOBILE", MOBILE, CLIENT))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(AuthErrorCode.OTP_RESEND_COOLDOWN));
        verify(repository, never()).save(any());
    }

    @Test
    void resendAfterCooldownIsAllowed() {
        AuthChallenge old = challenge(NOW.minusSeconds(31), "123456");
        when(repository.findFirstByAuthTypeAndIdentityTypeAndIdentityValueOrderByCreatedAtDesc(TYPE, "MOBILE", MOBILE))
                .thenReturn(Optional.of(old));

        assertThat(otpService.issue(TYPE, "MOBILE", MOBILE, CLIENT).challengeId()).isNotBlank();
    }

    @Test
    void correctOtpVerifiesTheChallenge() {
        AuthChallenge challenge = pending(NOW.minusSeconds(60), "123456");

        otpService.verify(TYPE, "MOBILE", MOBILE, "123456", CLIENT);

        assertThat(challenge.getStatus()).isEqualTo(ChallengeStatus.VERIFIED);
    }

    @Test
    void wrongOtpCountsAttemptAndTellsRemaining() {
        AuthChallenge challenge = pending(NOW.minusSeconds(60), "123456");

        assertThatThrownBy(() -> otpService.verify(TYPE, "MOBILE", MOBILE, "000000", CLIENT))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.errorCode()).isEqualTo(AuthErrorCode.OTP_INVALID);
                    assertThat(e.getMessage()).contains("2 attempt(s) left");
                });
        assertThat(challenge.getAttemptCount()).isEqualTo(1);
    }

    @Test
    void thirdWrongOtpLocksAndChecksIdentityLockout() {
        AuthChallenge challenge = pending(NOW.minusSeconds(60), "123456");
        challenge.registerFailedAttempt();
        challenge.registerFailedAttempt();

        assertThatThrownBy(() -> otpService.verify(TYPE, "MOBILE", MOBILE, "000000", CLIENT))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(AuthErrorCode.OTP_LOCKED));
        assertThat(challenge.getStatus()).isEqualTo(ChallengeStatus.LOCKED);
        verify(lockoutService).onChallengeLocked(TYPE, "MOBILE", MOBILE, CLIENT);
    }

    @Test
    void expiredOtpIsRejectedEvenIfCorrect() {
        AuthChallenge challenge = pending(NOW.minusSeconds(301), "123456");

        assertThatThrownBy(() -> otpService.verify(TYPE, "MOBILE", MOBILE, "123456", CLIENT))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(AuthErrorCode.OTP_EXPIRED));
        assertThat(challenge.getStatus()).isEqualTo(ChallengeStatus.EXPIRED);
    }

    @Test
    void verifyWithoutPendingOtpIsRejected() {
        when(repository.findFirstByAuthTypeAndIdentityTypeAndIdentityValueAndStatusOrderByCreatedAtDesc(
                anyString(), anyString(), anyString(), eq(ChallengeStatus.PENDING))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> otpService.verify(TYPE, "MOBILE", MOBILE, "123456", CLIENT))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(AuthErrorCode.OTP_NOT_FOUND));
    }

    @Test
    void verifyAfterLockSaysLockedEvenWithTheRightOtp() {
        AuthChallenge locked = challenge(NOW.minusSeconds(60), "123456");
        locked.registerFailedAttempt();
        locked.registerFailedAttempt();
        locked.registerFailedAttempt();
        when(repository.findFirstByAuthTypeAndIdentityTypeAndIdentityValueAndStatusOrderByCreatedAtDesc(
                anyString(), anyString(), anyString(), eq(ChallengeStatus.PENDING))).thenReturn(Optional.empty());
        when(repository.findFirstByAuthTypeAndIdentityTypeAndIdentityValueOrderByCreatedAtDesc(
                anyString(), anyString(), anyString())).thenReturn(Optional.of(locked));

        assertThatThrownBy(() -> otpService.verify(TYPE, "MOBILE", MOBILE, "123456", CLIENT))
                .isInstanceOfSatisfying(ApiException.class,
                        e -> assertThat(e.errorCode()).isEqualTo(AuthErrorCode.OTP_LOCKED));
    }

    private AuthChallenge challenge(Instant createdAt, String otp) {
        return new AuthChallenge("c1", TYPE, "MOBILE", MOBILE, hasher.hash("c1:" + otp), 3,
                createdAt, createdAt.plusSeconds(300));
    }

    private AuthChallenge pending(Instant createdAt, String otp) {
        AuthChallenge challenge = challenge(createdAt, otp);
        when(repository.findFirstByAuthTypeAndIdentityTypeAndIdentityValueAndStatusOrderByCreatedAtDesc(
                TYPE, "MOBILE", MOBILE, ChallengeStatus.PENDING)).thenReturn(Optional.of(challenge));
        return challenge;
    }
}

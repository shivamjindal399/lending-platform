package com.lending.auth.method;

import com.lending.auth.config.AuthProperties;
import com.lending.auth.lockout.LockoutService;
import com.lending.auth.otp.IssuedOtp;
import com.lending.auth.otp.OtpService;
import com.lending.auth.sms.SmsSendException;
import com.lending.auth.sms.SmsSender;
import com.lending.common.error.ApiException;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Mobile OTP login. Params: initiate {mobile}, verify {mobile, otp}.
 * The generic OTP rules live in OtpService; this class only adds the mobile-specific parts
 * (number format and SMS delivery).
 */
@Component
public class MobileOtpAuthMethod implements AuthMethod {

    public static final String TYPE = "MOBILE_OTP";

    private static final Pattern INDIAN_MOBILE = Pattern.compile("^[6-9][0-9]{9}$");

    private final OtpService otpService;
    private final LockoutService lockoutService;
    private final SmsSender smsSender;
    private final Pattern otpFormat;
    private final long resendAfterSeconds;
    private final long validMinutes;

    public MobileOtpAuthMethod(OtpService otpService, LockoutService lockoutService, SmsSender smsSender,
                               AuthProperties properties) {
        this.otpService = otpService;
        this.lockoutService = lockoutService;
        this.smsSender = smsSender;
        this.otpFormat = Pattern.compile("^[0-9]{" + properties.otp().length() + "}$");
        this.resendAfterSeconds = properties.otp().resendCooldown().toSeconds();
        this.validMinutes = properties.otp().ttl().toMinutes();
    }

    @Override
    public String type() {
        return TYPE;
    }

    @Override
    public InitiateResult initiate(AuthRequest request) {
        String mobile = requireMobile(request);
        lockoutService.ensureNotLocked(TYPE, IdentityTypes.MOBILE, mobile, request.client());

        IssuedOtp issued = otpService.issue(TYPE, IdentityTypes.MOBILE, mobile, request.client());
        try {
            smsSender.send(mobile, "Your login OTP is " + issued.otp() + ". It is valid for " + validMinutes
                    + " minutes. Do not share it with anyone.");
        } catch (SmsSendException e) {
            otpService.markSendFailed(issued.challengeId(), TYPE, IdentityTypes.MOBILE, mobile);
            throw new ApiException(AuthErrorCode.SMS_SEND_FAILED);
        }
        return new InitiateResult(issued.challengeId(), issued.expiresAt(), resendAfterSeconds);
    }

    @Override
    public VerifiedIdentity verify(AuthRequest request) {
        String mobile = requireMobile(request);
        String otp = request.param("otp");
        if (otp == null || !otpFormat.matcher(otp).matches()) {
            throw new ApiException(AuthErrorCode.INVALID_OTP_FORMAT);
        }
        lockoutService.ensureNotLocked(TYPE, IdentityTypes.MOBILE, mobile, request.client());

        otpService.verify(TYPE, IdentityTypes.MOBILE, mobile, otp, request.client());
        return new VerifiedIdentity(IdentityTypes.MOBILE, mobile);
    }

    private static String requireMobile(AuthRequest request) {
        String mobile = request.param("mobile");
        if (mobile == null || !INDIAN_MOBILE.matcher(mobile).matches()) {
            throw new ApiException(AuthErrorCode.INVALID_MOBILE);
        }
        return mobile;
    }
}

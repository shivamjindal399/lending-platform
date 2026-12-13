package com.lending.auth.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** All auth rules in one place (application.yml, "auth.*"), so they change without code edits. */
@ConfigurationProperties(prefix = "auth")
public record AuthProperties(
        Otp otp,
        Lockout lockout,
        Tokens tokens,
        Sms sms,
        String hmacKey,
        boolean devEndpointsEnabled) {

    /** OTP rules: 6 digits, valid 5 min, 3 wrong tries per OTP, 30 s before a resend. */
    public record Otp(int length, Duration ttl, int maxAttempts, Duration resendCooldown) {
    }

    /** Identity lockout: N locked OTPs inside the window locks the identity for the duration. */
    public record Lockout(int lockedChallengesThreshold, Duration window, Duration duration) {
    }

    /** Access token (JWT, short) and refresh token (opaque, long). Keys are Base64 DER EC P-256. */
    public record Tokens(
            String issuer,
            String audience,
            Duration accessTtl,
            Duration refreshTtl,
            String keyId,
            String privateKey,
            String publicKey) {
    }

    /** Mock SMS gateway. */
    public record Sms(String baseUrl, Duration connectTimeout, Duration readTimeout) {
    }
}

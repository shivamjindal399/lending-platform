package com.lending.auth.otp;

import java.time.Instant;

/** The plain OTP exists only in memory, long enough to hand it to the SMS gateway. */
public record IssuedOtp(String challengeId, String otp, Instant expiresAt) {

    @Override
    public String toString() {
        return "IssuedOtp[challengeId=" + challengeId + ", otp=******]";
    }
}

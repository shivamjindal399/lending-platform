package com.lending.auth.otp;

public enum ChallengeStatus {
    /** Sent and waiting for the user. Only the newest PENDING challenge can be verified. */
    PENDING,
    VERIFIED,
    EXPIRED,
    /** Max wrong attempts reached; the user must request a new OTP. */
    LOCKED,
    /** Replaced by a newer OTP for the same identity. */
    SUPERSEDED,
    /** The SMS gateway failed, so the user never received this OTP. */
    SEND_FAILED
}

package com.lending.auth.audit;

public enum AuditEventType {
    OTP_ISSUED,
    OTP_SEND_FAILED,
    VERIFY_SUCCEEDED,
    VERIFY_FAILED,
    OTP_LOCKED,
    ACCOUNT_LOCKED,
    LOGIN_BLOCKED,
    USER_CREATED,
    TOKEN_REFRESHED,
    REFRESH_REJECTED,
    LOGOUT
}

package com.lending.auth.method;

import com.lending.common.error.ErrorCode;
import org.springframework.http.HttpStatus;

public enum AuthErrorCode implements ErrorCode {

    UNSUPPORTED_AUTH_TYPE(HttpStatus.BAD_REQUEST, "This login method is not supported"),
    INVALID_MOBILE(HttpStatus.BAD_REQUEST, "Mobile must be a 10-digit Indian number"),
    INVALID_OTP_FORMAT(HttpStatus.BAD_REQUEST, "OTP must be 6 digits"),
    OTP_RESEND_COOLDOWN(HttpStatus.TOO_MANY_REQUESTS, "Please wait before requesting another OTP"),
    OTP_NOT_FOUND(HttpStatus.BAD_REQUEST, "No active OTP, please request a new one"),
    OTP_EXPIRED(HttpStatus.BAD_REQUEST, "OTP has expired, please request a new one"),
    OTP_INVALID(HttpStatus.BAD_REQUEST, "Incorrect OTP"),
    OTP_LOCKED(HttpStatus.LOCKED, "Too many wrong attempts, please request a new OTP"),
    ACCOUNT_LOCKED(HttpStatus.LOCKED, "Too many failed attempts, try again later"),
    SMS_SEND_FAILED(HttpStatus.BAD_GATEWAY, "Could not send OTP, please try again"),
    INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED, "Refresh token is invalid or expired"),
    SESSION_NOT_FOUND(HttpStatus.NOT_FOUND, "Session not found");

    private final HttpStatus httpStatus;
    private final String defaultMessage;

    AuthErrorCode(HttpStatus httpStatus, String defaultMessage) {
        this.httpStatus = httpStatus;
        this.defaultMessage = defaultMessage;
    }

    @Override
    public HttpStatus httpStatus() {
        return httpStatus;
    }

    @Override
    public String defaultMessage() {
        return defaultMessage;
    }
}

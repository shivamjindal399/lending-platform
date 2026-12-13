package com.lending.bff.gateway;

import com.lending.common.error.ErrorCode;
import org.springframework.http.HttpStatus;

public enum BffErrorCode implements ErrorCode {

    ROUTE_NOT_FOUND(HttpStatus.NOT_FOUND, "No such API"),
    TOKEN_MISSING(HttpStatus.UNAUTHORIZED, "Access token is required"),
    TOKEN_INVALID(HttpStatus.UNAUTHORIZED, "Access token is invalid"),
    TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED, "Access token has expired"),
    SESSION_REVOKED(HttpStatus.UNAUTHORIZED, "Session has ended, please log in again"),
    CUSTOMER_NOT_REGISTERED(HttpStatus.FORBIDDEN, "Please complete registration first"),
    INVALID_CUSTOMER_STATE(HttpStatus.FORBIDDEN, "This action is not allowed in the current customer state"),
    RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, "Too many requests, please try again later"),
    REQUEST_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE, "Request body is too large");

    private final HttpStatus httpStatus;
    private final String defaultMessage;

    BffErrorCode(HttpStatus httpStatus, String defaultMessage) {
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

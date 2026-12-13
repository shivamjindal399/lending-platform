package com.lending.common.error;

import org.springframework.http.HttpStatus;

/** Error codes shared by all services. Service-specific codes live in each service. */
public enum CommonErrorCode implements ErrorCode {

    VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "Request validation failed"),
    MALFORMED_REQUEST(HttpStatus.BAD_REQUEST, "Request body is missing or malformed"),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "Authentication required"),
    SERVICE_UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "Invalid or missing service token"),
    SERVICE_FORBIDDEN(HttpStatus.FORBIDDEN, "Calling service is not allowed to use this endpoint"),
    FORBIDDEN(HttpStatus.FORBIDDEN, "Not allowed"),
    NOT_FOUND(HttpStatus.NOT_FOUND, "Resource not found"),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "HTTP method not allowed"),
    VERSION_CONFLICT(HttpStatus.CONFLICT, "Resource was modified by another request, reload and retry"),
    DUPLICATE_RESOURCE(HttpStatus.CONFLICT, "Resource already exists"),
    DOWNSTREAM_ERROR(HttpStatus.BAD_GATEWAY, "A dependent service failed"),
    DOWNSTREAM_TIMEOUT(HttpStatus.GATEWAY_TIMEOUT, "A dependent service timed out"),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Something went wrong");

    private final HttpStatus httpStatus;
    private final String defaultMessage;

    CommonErrorCode(HttpStatus httpStatus, String defaultMessage) {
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

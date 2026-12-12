package com.lending.common.error;

import org.springframework.http.HttpStatus;

/**
 * Implemented by each service's own error enum, so every error code carries its HTTP status
 * and a default message in one place.
 */
public interface ErrorCode {

    /** The code sent to clients, e.g. OTP_LOCKED. Enums get this for free from name(). */
    String name();

    HttpStatus httpStatus();

    String defaultMessage();
}

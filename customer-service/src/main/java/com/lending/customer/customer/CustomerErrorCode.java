package com.lending.customer.customer;

import com.lending.common.error.ErrorCode;
import org.springframework.http.HttpStatus;

public enum CustomerErrorCode implements ErrorCode {

    CUSTOMER_NOT_FOUND(HttpStatus.NOT_FOUND, "Customer not found"),
    CUSTOMER_ALREADY_REGISTERED(HttpStatus.CONFLICT, "A customer is already registered for this user"),
    PAN_ALREADY_REGISTERED(HttpStatus.CONFLICT, "This PAN is already registered with another customer"),
    NOT_ELIGIBLE_AGE(HttpStatus.UNPROCESSABLE_CONTENT, "Applicant must be between 18 and 65 years old"),
    IDEMPOTENCY_KEY_REUSED(HttpStatus.UNPROCESSABLE_CONTENT, "Idempotency-Key was already used with a different request"),
    KYC_FIELDS_LOCKED(HttpStatus.CONFLICT, "Name, date of birth and PAN cannot change once KYC has started"),
    INVALID_STATUS_TRANSITION(HttpStatus.CONFLICT, "This status change is not allowed");

    private final HttpStatus httpStatus;
    private final String defaultMessage;

    CustomerErrorCode(HttpStatus httpStatus, String defaultMessage) {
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

package com.lending.kyc.request;

import com.lending.common.error.ErrorCode;
import org.springframework.http.HttpStatus;

public enum KycErrorCode implements ErrorCode {

    KYC_TYPE_NOT_SUPPORTED(HttpStatus.BAD_REQUEST, "This KYC type is not available"),
    KYC_ALREADY_IN_PROGRESS(HttpStatus.CONFLICT, "A KYC verification is already in progress"),
    KYC_ALREADY_VERIFIED(HttpStatus.CONFLICT, "KYC is already verified"),
    CUSTOMER_NOT_ELIGIBLE_FOR_KYC(HttpStatus.CONFLICT, "Customer is not in a state that allows KYC"),
    KYC_REQUEST_NOT_FOUND(HttpStatus.NOT_FOUND, "KYC request not found");

    private final HttpStatus httpStatus;
    private final String defaultMessage;

    KycErrorCode(HttpStatus httpStatus, String defaultMessage) {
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

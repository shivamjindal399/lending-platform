package com.lending.kyc.customer;

/** A call to Customer Service failed. retryable = worth trying again later (timeout, 5xx, version conflict). */
public class CustomerCallException extends RuntimeException {

    private final boolean retryable;

    public CustomerCallException(String message, boolean retryable) {
        super(message);
        this.retryable = retryable;
    }

    public boolean isRetryable() {
        return retryable;
    }
}

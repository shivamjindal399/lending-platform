package com.lending.kyc.provider;

/**
 * A provider call failed.
 * transientFailure = true for timeouts / 5xx (worth retrying), false for 4xx or bad data (retrying won't help).
 */
public class ProviderException extends RuntimeException {

    private final String code;
    private final boolean transientFailure;

    public ProviderException(String code, String message, boolean transientFailure) {
        super(message);
        this.code = code;
        this.transientFailure = transientFailure;
    }

    public String code() {
        return code;
    }

    public boolean isTransient() {
        return transientFailure;
    }
}

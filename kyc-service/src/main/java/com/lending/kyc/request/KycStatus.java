package com.lending.kyc.request;

public enum KycStatus {
    IN_PROGRESS,
    /** Registry record found and it matches the customer. */
    VERIFIED,
    /** Registry answered, but there is no record or it does not match (customer data problem). */
    REJECTED,
    /** Registry could not be reached / errored after retries (our or their problem, not the customer's). */
    FAILED
}

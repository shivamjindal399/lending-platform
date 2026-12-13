package com.lending.kyc.flow;

/**
 * Strategy for one KYC type. CKYC today; OKYC, DigiLocker, VKYC, PAN verification later.
 * The processor, persistence, audit, retries and customer notification are shared;
 * a new type only implements its own steps and returns an outcome.
 */
public interface KycFlow {

    /** Matches kyc_type_config.kyc_type, e.g. "CKYC". */
    String type();

    /**
     * Runs the provider steps. Returns VERIFIED or REJECTED.
     * Throws ProviderException when the provider is unavailable (the processor turns that into FAILED).
     */
    KycOutcome execute(KycContext context);
}

package com.lending.customer.customer;

import java.util.Map;
import java.util.Set;

/**
 * Customer lifecycle. The allowed moves are written down once, here:
 *
 *   REGISTERED ──> KYC_PENDING ──> KYC_VERIFIED (final)
 *        ^              │  │
 *        │              │  └──> KYC_REJECTED ──> KYC_PENDING (retry)
 *        └──────────────┘ (KYC failed for a technical reason: user may retry)
 */
public enum CustomerStatus {
    REGISTERED,
    KYC_PENDING,
    KYC_VERIFIED,
    KYC_REJECTED;

    private static final Map<CustomerStatus, Set<CustomerStatus>> ALLOWED = Map.of(
            REGISTERED, Set.of(KYC_PENDING),
            KYC_PENDING, Set.of(KYC_VERIFIED, KYC_REJECTED, REGISTERED),
            KYC_REJECTED, Set.of(KYC_PENDING),
            KYC_VERIFIED, Set.of());

    public boolean canMoveTo(CustomerStatus target) {
        return ALLOWED.get(this).contains(target);
    }

    /** Name, DOB and PAN come from KYC, so they are frozen while KYC runs and after it succeeds. */
    public boolean kycFieldsLocked() {
        return this == KYC_PENDING || this == KYC_VERIFIED;
    }
}

package com.lending.kyc.outbox;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.lending.kyc.flow.KycOutcome;

/** Body of PUT /internal/customers/{id}/status, exactly as Customer Service expects it. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record CustomerStatusEvent(String status, String eventId, String reason, KycAddress kycAddress) {

    public record KycAddress(String source, Address address) {
    }

    public record Address(String line1, String line2, String city, String state, String pincode) {
    }

    public static KycAddress from(KycOutcome.VerifiedAddress a) {
        return a == null ? null
                : new KycAddress(a.source(), new Address(a.line1(), a.line2(), a.city(), a.state(), a.pincode()));
    }
}

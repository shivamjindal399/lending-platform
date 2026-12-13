package com.lending.kyc.flow;

import com.lending.kyc.request.KycStatus;
import java.util.List;
import java.util.Map;

/**
 * Result of a KYC flow, in a type-neutral shape:
 * referenceNumber (CKYC number, OKYC reference...), matchScores, extractedData (stored encrypted),
 * an address to give back to Customer Service, and document references.
 */
public record KycOutcome(
        KycStatus status,
        String failureCode,
        String failureReason,
        String referenceNumber,
        Map<String, Object> matchScores,
        Object extractedData,
        VerifiedAddress address,
        List<Document> documents) {

    public record VerifiedAddress(String source, String line1, String line2, String city, String state, String pincode) {
    }

    public record Document(String type, String storageRef) {
    }

    public static KycOutcome failed(String code, String reason) {
        return new KycOutcome(KycStatus.FAILED, code, reason, null, null, null, null, List.of());
    }
}

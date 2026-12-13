package com.lending.kyc.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.List;
import java.util.Map;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record KycRequestResponse(
        String kycRequestId,
        String customerId,
        String kycType,
        String status,
        String failureCode,
        String failureReason,
        Result result,
        List<Step> steps,
        Instant createdAt,
        Instant completedAt) {

    /** referenceNumber is masked: only the last 4 digits are shown. */
    public record Result(String decision, String referenceNumber, Map<String, Object> matchScores) {
    }

    public record Step(String step, int attempt, String status, long durationMs, String errorCode) {
    }
}

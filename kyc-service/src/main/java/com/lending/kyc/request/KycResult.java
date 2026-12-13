package com.lending.kyc.request;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Outcome of one attempt; type-specific data is JSON (scores) or encrypted JSON (extracted data). */
@Entity
@Table(name = "kyc_results")
public class KycResult {

    @Id
    @Column(name = "request_id")
    private String requestId;

    @Column(nullable = false)
    private String decision;

    @Column(name = "reference_number")
    private String referenceNumber;

    @Column(name = "match_scores", columnDefinition = "json")
    private String matchScoresJson;

    @Column(name = "extracted_data_enc")
    private String extractedDataEncrypted;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected KycResult() {
    }

    public KycResult(String requestId, String decision, String referenceNumber, String matchScoresJson,
                     String extractedDataEncrypted, Instant createdAt) {
        this.requestId = requestId;
        this.decision = decision;
        this.referenceNumber = referenceNumber;
        this.matchScoresJson = matchScoresJson;
        this.extractedDataEncrypted = extractedDataEncrypted;
        this.createdAt = createdAt;
    }

    public String getDecision() { return decision; }
    public String getReferenceNumber() { return referenceNumber; }
    public String getMatchScoresJson() { return matchScoresJson; }
}

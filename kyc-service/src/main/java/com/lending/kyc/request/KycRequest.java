package com.lending.kyc.request;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;

/** One KYC attempt for one customer and one KYC type. */
@Entity
@Table(name = "kyc_requests")
public class KycRequest {

    @Id
    private String id;

    @Column(name = "customer_id", nullable = false)
    private String customerId;

    @Column(name = "kyc_type", nullable = false)
    private String kycType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private KycStatus status;

    @Column(name = "failure_code")
    private String failureCode;

    @Column(name = "failure_reason")
    private String failureReason;

    @Version
    private long version;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected KycRequest() {
    }

    public KycRequest(String id, String customerId, String kycType, Instant now) {
        this.id = id;
        this.customerId = customerId;
        this.kycType = kycType;
        this.status = KycStatus.IN_PROGRESS;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void complete(KycStatus finalStatus, String failureCode, String failureReason, Instant now) {
        if (finalStatus == KycStatus.IN_PROGRESS) {
            throw new IllegalArgumentException("A completed request needs a final status");
        }
        this.status = finalStatus;
        this.failureCode = failureCode;
        this.failureReason = failureReason;
        this.completedAt = now;
        this.updatedAt = now;
    }

    public String getId() { return id; }
    public String getCustomerId() { return customerId; }
    public String getKycType() { return kycType; }
    public KycStatus getStatus() { return status; }
    public String getFailureCode() { return failureCode; }
    public String getFailureReason() { return failureReason; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getCompletedAt() { return completedAt; }
}

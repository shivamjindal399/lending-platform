package com.lending.kyc.provider;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Audit row for one HTTP exchange with a KYC provider. Payloads are encrypted (they hold PII). */
@Entity
@Table(name = "kyc_provider_calls")
public class ProviderCall {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "request_id", nullable = false)
    private String requestId;

    @Column(nullable = false)
    private String provider;

    @Column(nullable = false)
    private String operation;

    @Column(name = "request_payload_enc", nullable = false)
    private String requestPayloadEncrypted;

    @Column(name = "response_payload_enc")
    private String responsePayloadEncrypted;

    @Column(name = "http_status")
    private Integer httpStatus;

    @Column(nullable = false)
    private String outcome;

    @Column(name = "latency_ms", nullable = false)
    private long latencyMs;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ProviderCall() {
    }

    public ProviderCall(String requestId, String provider, String operation, String requestPayloadEncrypted,
                        String responsePayloadEncrypted, Integer httpStatus, String outcome, long latencyMs,
                        Instant createdAt) {
        this.requestId = requestId;
        this.provider = provider;
        this.operation = operation;
        this.requestPayloadEncrypted = requestPayloadEncrypted;
        this.responsePayloadEncrypted = responsePayloadEncrypted;
        this.httpStatus = httpStatus;
        this.outcome = outcome;
        this.latencyMs = latencyMs;
        this.createdAt = createdAt;
    }
}

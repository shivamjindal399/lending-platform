package com.lending.kyc.request;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;

/** One try of one step (e.g. SEARCH attempt 2), with timing and error. */
@Entity
@Table(name = "kyc_request_steps")
public class KycRequestStep {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "request_id", nullable = false)
    private String requestId;

    @Column(name = "step_name", nullable = false)
    private String stepName;

    @Column(nullable = false)
    private int attempt;

    @Column(nullable = false)
    private String status;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "finished_at", nullable = false)
    private Instant finishedAt;

    @Column(name = "duration_ms", nullable = false)
    private long durationMs;

    @Column(name = "error_code")
    private String errorCode;

    @Column(name = "error_message")
    private String errorMessage;

    protected KycRequestStep() {
    }

    public KycRequestStep(String requestId, String stepName, int attempt, boolean succeeded, Instant startedAt,
                          Instant finishedAt, String errorCode, String errorMessage) {
        this.requestId = requestId;
        this.stepName = stepName;
        this.attempt = attempt;
        this.status = succeeded ? "SUCCEEDED" : "FAILED";
        this.startedAt = startedAt;
        this.finishedAt = finishedAt;
        this.durationMs = Duration.between(startedAt, finishedAt).toMillis();
        this.errorCode = errorCode;
        this.errorMessage = errorMessage == null || errorMessage.length() <= 255 ? errorMessage : errorMessage.substring(0, 255);
    }

    public String getStepName() { return stepName; }
    public int getAttempt() { return attempt; }
    public String getStatus() { return status; }
    public long getDurationMs() { return durationMs; }
    public String getErrorCode() { return errorCode; }
}

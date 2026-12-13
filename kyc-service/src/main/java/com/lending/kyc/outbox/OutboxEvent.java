package com.lending.kyc.outbox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;

@Entity
@Table(name = "outbox_events")
public class OutboxEvent {

    public static final String PENDING = "PENDING";
    public static final String SENT = "SENT";
    /** Will never succeed (e.g. rejected as an invalid transition): parked for a human to look at. */
    public static final String DEAD = "DEAD";

    private static final Duration MAX_BACKOFF = Duration.ofMinutes(5);

    @Id
    private String id;

    @Column(name = "aggregate_type", nullable = false)
    private String aggregateType;

    @Column(name = "aggregate_id", nullable = false)
    private String aggregateId;

    @Column(name = "event_type", nullable = false)
    private String eventType;

    @Column(nullable = false, columnDefinition = "json")
    private String payload;

    @Column(nullable = false)
    private String status;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "last_error")
    private String lastError;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "sent_at")
    private Instant sentAt;

    protected OutboxEvent() {
    }

    public OutboxEvent(String id, String aggregateType, String aggregateId, String eventType, String payload,
                       Instant now) {
        this.id = id;
        this.aggregateType = aggregateType;
        this.aggregateId = aggregateId;
        this.eventType = eventType;
        this.payload = payload;
        this.status = PENDING;
        this.nextAttemptAt = now;
        this.createdAt = now;
    }

    public boolean isDue(Instant now) {
        return !nextAttemptAt.isAfter(now);
    }

    public void markSent(Instant now) {
        status = SENT;
        sentAt = now;
        attempts++;
    }

    /** Exponential backoff: 2 s, 4 s, 8 s ... capped at 5 minutes. */
    public void scheduleRetry(String error, Instant now) {
        attempts++;
        lastError = truncate(error);
        Duration wait = Duration.ofSeconds(1L << Math.min(attempts, 8));
        nextAttemptAt = now.plus(wait.compareTo(MAX_BACKOFF) > 0 ? MAX_BACKOFF : wait);
    }

    public void markDead(String error) {
        attempts++;
        status = DEAD;
        lastError = truncate(error);
    }

    private static String truncate(String value) {
        return value == null || value.length() <= 255 ? value : value.substring(0, 255);
    }

    public String getId() { return id; }
    public String getAggregateId() { return aggregateId; }
    public String getPayload() { return payload; }
    public String getStatus() { return status; }
    public int getAttempts() { return attempts; }
}

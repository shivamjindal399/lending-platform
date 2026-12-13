package com.lending.customer.status;

import com.lending.customer.customer.CustomerStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Append-only: one row per status change. */
@Entity
@Table(name = "customer_status_history")
public class CustomerStatusHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "customer_id", nullable = false)
    private String customerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status")
    private CustomerStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false)
    private CustomerStatus toStatus;

    @Column(name = "changed_by", nullable = false)
    private String changedBy;

    private String reason;

    @Column(name = "event_id")
    private String eventId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected CustomerStatusHistory() {
    }

    public CustomerStatusHistory(String customerId, CustomerStatus fromStatus, CustomerStatus toStatus,
                                 String changedBy, String reason, String eventId, Instant createdAt) {
        this.customerId = customerId;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.changedBy = changedBy;
        this.reason = reason;
        this.eventId = eventId;
        this.createdAt = createdAt;
    }

    public CustomerStatus getFromStatus() { return fromStatus; }
    public CustomerStatus getToStatus() { return toStatus; }
    public String getChangedBy() { return changedBy; }
    public String getReason() { return reason; }
    public Instant getCreatedAt() { return createdAt; }
}

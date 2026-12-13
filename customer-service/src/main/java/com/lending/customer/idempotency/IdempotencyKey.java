package com.lending.customer.idempotency;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.io.Serializable;
import java.time.Instant;

@Entity
@Table(name = "idempotency_keys")
public class IdempotencyKey {

    @Embeddable
    public record Id(@Column(name = "user_id") String userId,
                     @Column(name = "idempotency_key") String key) implements Serializable {
    }

    @EmbeddedId
    private Id id;

    @Column(name = "request_hash", nullable = false)
    private String requestHash;

    @Column(name = "customer_id", nullable = false)
    private String customerId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected IdempotencyKey() {
    }

    public IdempotencyKey(Id id, String requestHash, String customerId, Instant createdAt) {
        this.id = id;
        this.requestHash = requestHash;
        this.customerId = customerId;
        this.createdAt = createdAt;
    }

    public String getRequestHash() { return requestHash; }
    public String getCustomerId() { return customerId; }
}

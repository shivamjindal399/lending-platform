package com.lending.auth.identity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** (identity_type, identity_value) -> user. Unique per type + value, so one mobile = one user. */
@Entity
@Table(name = "auth_identities")
public class AuthIdentity {

    @Id
    private String id;

    @Column(name = "user_id", nullable = false)
    private String userId;

    @Column(name = "identity_type", nullable = false)
    private String identityType;

    @Column(name = "identity_value", nullable = false)
    private String identityValue;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AuthIdentity() {
    }

    public AuthIdentity(String id, String userId, String identityType, String identityValue, Instant now) {
        this.id = id;
        this.userId = userId;
        this.identityType = identityType;
        this.identityValue = identityValue;
        this.verifiedAt = now;
        this.createdAt = now;
    }

    public String getUserId() {
        return userId;
    }

    public String getIdentityValue() {
        return identityValue;
    }
}

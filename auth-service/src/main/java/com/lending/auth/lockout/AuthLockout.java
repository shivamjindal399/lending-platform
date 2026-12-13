package com.lending.auth.lockout;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "auth_lockouts")
public class AuthLockout {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "identity_type", nullable = false)
    private String identityType;

    @Column(name = "identity_value", nullable = false)
    private String identityValue;

    @Column(nullable = false)
    private String reason;

    @Column(name = "locked_until", nullable = false)
    private Instant lockedUntil;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AuthLockout() {
    }

    public AuthLockout(String identityType, String identityValue, String reason, Instant createdAt, Instant lockedUntil) {
        this.identityType = identityType;
        this.identityValue = identityValue;
        this.reason = reason;
        this.createdAt = createdAt;
        this.lockedUntil = lockedUntil;
    }

    public Instant getLockedUntil() {
        return lockedUntil;
    }
}

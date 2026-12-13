package com.lending.auth.otp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * One OTP challenge. The OTP rules that depend only on this row (expiry, attempt counting,
 * status changes) live here, so they can be unit-tested without a database.
 */
@Entity
@Table(name = "auth_challenges")
public class AuthChallenge {

    @Id
    private String id;

    @Column(name = "auth_type", nullable = false)
    private String authType;

    @Column(name = "identity_type", nullable = false)
    private String identityType;

    @Column(name = "identity_value", nullable = false)
    private String identityValue;

    @Column(name = "secret_hash", nullable = false)
    private String secretHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ChallengeStatus status;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "max_attempts", nullable = false)
    private int maxAttempts;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AuthChallenge() {
    }

    public AuthChallenge(String id, String authType, String identityType, String identityValue,
                         String secretHash, int maxAttempts, Instant createdAt, Instant expiresAt) {
        this.id = id;
        this.authType = authType;
        this.identityType = identityType;
        this.identityValue = identityValue;
        this.secretHash = secretHash;
        this.maxAttempts = maxAttempts;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
        this.status = ChallengeStatus.PENDING;
    }

    public boolean isExpired(Instant now) {
        return !now.isBefore(expiresAt);
    }

    /**
     * Counts a wrong OTP.
     *
     * @return true if this attempt used up the last try and the challenge is now LOCKED
     */
    public boolean registerFailedAttempt() {
        attemptCount++;
        if (attemptCount >= maxAttempts) {
            status = ChallengeStatus.LOCKED;
            return true;
        }
        return false;
    }

    public int remainingAttempts() {
        return Math.max(0, maxAttempts - attemptCount);
    }

    public void markVerified(Instant now) {
        status = ChallengeStatus.VERIFIED;
        verifiedAt = now;
    }

    public void markExpired() {
        status = ChallengeStatus.EXPIRED;
    }

    public void markSendFailed() {
        status = ChallengeStatus.SEND_FAILED;
    }

    public String getId() {
        return id;
    }

    public String getSecretHash() {
        return secretHash;
    }

    public ChallengeStatus getStatus() {
        return status;
    }

    public int getAttemptCount() {
        return attemptCount;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}

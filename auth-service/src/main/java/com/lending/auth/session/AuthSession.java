package com.lending.auth.session;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** One login on one device. Revoking it kills its refresh token and (via introspection) its access tokens. */
@Entity
@Table(name = "auth_sessions")
public class AuthSession {

    public enum Status { ACTIVE, REVOKED }

    @Id
    private String id;

    @Column(name = "user_id", nullable = false)
    private String userId;

    @Column(name = "auth_type", nullable = false)
    private String authType;

    @Column(name = "refresh_token_hash", nullable = false)
    private String refreshTokenHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status;

    @Column(name = "device_id")
    private String deviceId;

    @Column(name = "user_agent")
    private String userAgent;

    @Column(name = "ip_address")
    private String ipAddress;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "last_refreshed_at")
    private Instant lastRefreshedAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "revoke_reason")
    private String revokeReason;

    protected AuthSession() {
    }

    public AuthSession(String id, String userId, String authType, String refreshTokenHash,
                       String deviceId, String userAgent, String ipAddress, Instant now, Instant expiresAt) {
        this.id = id;
        this.userId = userId;
        this.authType = authType;
        this.refreshTokenHash = refreshTokenHash;
        this.deviceId = deviceId;
        this.userAgent = userAgent;
        this.ipAddress = ipAddress;
        this.createdAt = now;
        this.expiresAt = expiresAt;
        this.status = Status.ACTIVE;
    }

    public boolean isActive(Instant now) {
        return status == Status.ACTIVE && now.isBefore(expiresAt);
    }

    /** Refresh-token rotation: the old token stops working the moment the new hash is stored. */
    public void rotateRefreshToken(String newHash, Instant now) {
        this.refreshTokenHash = newHash;
        this.lastRefreshedAt = now;
    }

    public void revoke(String reason, Instant now) {
        if (status == Status.ACTIVE) {
            status = Status.REVOKED;
            revokedAt = now;
            revokeReason = reason;
        }
    }

    public String getId() {
        return id;
    }

    public String getUserId() {
        return userId;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }
}

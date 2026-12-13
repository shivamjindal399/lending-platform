package com.lending.auth.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/** Append-only audit row. Built through AuditService; never updated. */
@Entity
@Table(name = "auth_audit_events")
public class AuthAuditEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false)
    private AuditEventType eventType;

    @Column(name = "auth_type")
    private String authType;

    @Column(name = "identity_type")
    private String identityType;

    @Column(name = "identity_value")
    private String identityValue;

    @Column(name = "user_id")
    private String userId;

    @Column(name = "challenge_id")
    private String challengeId;

    @Column(name = "session_id")
    private String sessionId;

    private String reason;

    @Column(name = "ip_address")
    private String ipAddress;

    @Column(name = "user_agent")
    private String userAgent;

    @Column(name = "request_id")
    private String requestId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected AuthAuditEvent() {
    }

    AuthAuditEvent(AuditEventType eventType, Instant createdAt) {
        this.eventType = eventType;
        this.createdAt = createdAt;
    }

    AuthAuditEvent authType(String value) { this.authType = value; return this; }
    AuthAuditEvent identity(String type, String value) { this.identityType = type; this.identityValue = value; return this; }
    AuthAuditEvent userId(String value) { this.userId = value; return this; }
    AuthAuditEvent challengeId(String value) { this.challengeId = value; return this; }
    AuthAuditEvent sessionId(String value) { this.sessionId = value; return this; }
    AuthAuditEvent reason(String value) { this.reason = value; return this; }
    AuthAuditEvent requestId(String value) { this.requestId = value; return this; }
    AuthAuditEvent client(String ip, String agent) { this.ipAddress = ip; this.userAgent = agent; return this; }

    public AuditEventType getEventType() {
        return eventType;
    }

    public String getReason() {
        return reason;
    }
}

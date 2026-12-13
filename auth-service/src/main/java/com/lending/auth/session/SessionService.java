package com.lending.auth.session;

import com.lending.auth.audit.AuditEventType;
import com.lending.auth.audit.AuditService;
import com.lending.auth.config.AuthProperties;
import com.lending.auth.method.AuthErrorCode;
import com.lending.auth.method.ClientInfo;
import com.lending.common.crypto.HmacHasher;
import com.lending.common.error.ApiException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sessions are the source of truth for "is this login still valid", kept in MySQL.
 * Refresh tokens are random 256-bit strings; only their HMAC is stored.
 */
@Service
public class SessionService {

    private final AuthSessionRepository repository;
    private final HmacHasher hasher;
    private final SecureRandom random;
    private final AuditService auditService;
    private final Duration refreshTtl;
    private final Clock clock;

    public SessionService(AuthSessionRepository repository, HmacHasher hasher, SecureRandom random,
                          AuditService auditService, AuthProperties properties, Clock clock) {
        this.repository = repository;
        this.hasher = hasher;
        this.random = random;
        this.auditService = auditService;
        this.refreshTtl = properties.tokens().refreshTtl();
        this.clock = clock;
    }

    @Transactional
    public IssuedSession create(String userId, String authType, ClientInfo client) {
        Instant now = clock.instant();
        String refreshToken = newRefreshToken();
        AuthSession session = new AuthSession(UUID.randomUUID().toString(), userId, authType,
                hasher.hash(refreshToken), client.deviceId(), client.userAgent(), client.ipAddress(),
                now, now.plus(refreshTtl));
        repository.save(session);
        return new IssuedSession(session.getId(), userId, refreshToken, session.getExpiresAt());
    }

    /**
     * Exchanges a refresh token for a new one (rotation). The session keeps its id and its
     * absolute expiry, so a session can never be extended beyond refreshTtl from login.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public IssuedSession rotate(String refreshToken, ClientInfo client) {
        Instant now = clock.instant();
        AuthSession session = repository.findByRefreshTokenHash(hasher.hash(refreshToken))
                .filter(s -> s.isActive(now))
                .orElseThrow(() -> {
                    auditService.event(AuditEventType.REFRESH_REJECTED).reason("UNKNOWN_REVOKED_OR_EXPIRED")
                            .client(client).save();
                    return new ApiException(AuthErrorCode.INVALID_REFRESH_TOKEN);
                });

        String newRefreshToken = newRefreshToken();
        session.rotateRefreshToken(hasher.hash(newRefreshToken), now);
        auditService.event(AuditEventType.TOKEN_REFRESHED).userId(session.getUserId())
                .sessionId(session.getId()).client(client).save();
        return new IssuedSession(session.getId(), session.getUserId(), newRefreshToken, session.getExpiresAt());
    }

    /** Logout. Idempotent: logging out an already revoked session is not an error. */
    @Transactional
    public void revoke(String sessionId, String reason, ClientInfo client) {
        AuthSession session = repository.findById(sessionId)
                .orElseThrow(() -> new ApiException(AuthErrorCode.SESSION_NOT_FOUND));
        session.revoke(reason, clock.instant());
        auditService.event(AuditEventType.LOGOUT).userId(session.getUserId()).sessionId(sessionId)
                .reason(reason).client(client).save();
    }

    @Transactional(readOnly = true)
    public Optional<AuthSession> findActive(String sessionId) {
        Instant now = clock.instant();
        return repository.findById(sessionId).filter(s -> s.isActive(now));
    }

    private String newRefreshToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}

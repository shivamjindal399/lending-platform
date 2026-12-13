-- Auth Service schema (auth_db).
-- Extensibility rule: auth methods and identity kinds are VARCHAR values, not MySQL ENUMs,
-- so adding EMAIL_OTP / MPIN / BIOMETRIC / SSO needs new rows, never ALTER TABLE.

-- The person. Holds no login details: those live in identities and credentials.
CREATE TABLE users (
    id          CHAR(36)    NOT NULL,
    status      VARCHAR(20) NOT NULL,              -- ACTIVE, DISABLED
    created_at  DATETIME(6) NOT NULL,
    updated_at  DATETIME(6) NOT NULL,
    PRIMARY KEY (id)
);

-- Something that identifies a user: MOBILE now; EMAIL, AADHAAR, SSO_SUBJECT later.
-- One user can have many identities; each identity value belongs to exactly one user.
CREATE TABLE auth_identities (
    id              CHAR(36)     NOT NULL,
    user_id         CHAR(36)     NOT NULL,
    identity_type   VARCHAR(30)  NOT NULL,
    identity_value  VARCHAR(255) NOT NULL,
    verified_at     DATETIME(6)  NULL,
    created_at      DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_identity_type_value UNIQUE (identity_type, identity_value),
    CONSTRAINT fk_identity_user FOREIGN KEY (user_id) REFERENCES users (id),
    INDEX idx_identity_user (user_id)
);

-- Long-lived secrets for future methods (MPIN hash, password hash, biometric public key,
-- SSO link). Not used by mobile OTP; present so new methods need no schema change.
CREATE TABLE auth_credentials (
    id           CHAR(36)     NOT NULL,
    user_id      CHAR(36)     NOT NULL,
    auth_type    VARCHAR(30)  NOT NULL,             -- MPIN, PASSWORD, BIOMETRIC, ...
    secret_hash  VARCHAR(255) NULL,
    metadata     JSON         NULL,                 -- method-specific data (device id, key id, ...)
    status       VARCHAR(20)  NOT NULL,             -- ACTIVE, REVOKED
    created_at   DATETIME(6)  NOT NULL,
    updated_at   DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_credential_user_type UNIQUE (user_id, auth_type),
    CONSTRAINT fk_credential_user FOREIGN KEY (user_id) REFERENCES users (id)
);

-- One-time challenges (mobile OTP now, email OTP later). The OTP itself is never stored:
-- only HMAC(challenge_id:otp) with a key kept outside the database.
CREATE TABLE auth_challenges (
    id              CHAR(36)     NOT NULL,
    auth_type       VARCHAR(30)  NOT NULL,
    identity_type   VARCHAR(30)  NOT NULL,
    identity_value  VARCHAR(255) NOT NULL,
    secret_hash     CHAR(64)     NOT NULL,
    status          VARCHAR(20)  NOT NULL,          -- PENDING, VERIFIED, EXPIRED, LOCKED, SUPERSEDED, SEND_FAILED
    attempt_count   INT          NOT NULL DEFAULT 0,
    max_attempts    INT          NOT NULL,
    expires_at      DATETIME(6)  NOT NULL,
    verified_at     DATETIME(6)  NULL,
    created_at      DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    -- latest challenge per identity (cooldown, verify) and lockout counting
    INDEX idx_challenge_identity (identity_type, identity_value, created_at)
);

-- One row per login on a device. The refresh token is stored only as an HMAC hash,
-- so each device's session can be revoked on its own.
CREATE TABLE auth_sessions (
    id                  CHAR(36)     NOT NULL,
    user_id             CHAR(36)     NOT NULL,
    auth_type           VARCHAR(30)  NOT NULL,      -- how this session was created
    refresh_token_hash  CHAR(64)     NOT NULL,
    status              VARCHAR(20)  NOT NULL,      -- ACTIVE, REVOKED
    device_id           VARCHAR(100) NULL,
    user_agent          VARCHAR(255) NULL,
    ip_address          VARCHAR(45)  NULL,
    created_at          DATETIME(6)  NOT NULL,
    last_refreshed_at   DATETIME(6)  NULL,
    expires_at          DATETIME(6)  NOT NULL,      -- absolute end of the refresh token
    revoked_at          DATETIME(6)  NULL,
    revoke_reason       VARCHAR(50)  NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_session_refresh_hash UNIQUE (refresh_token_hash),
    CONSTRAINT fk_session_user FOREIGN KEY (user_id) REFERENCES users (id),
    INDEX idx_session_user_status (user_id, status)
);

-- Identity-level lockouts after repeated failures (works before a user exists).
CREATE TABLE auth_lockouts (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    identity_type   VARCHAR(30)  NOT NULL,
    identity_value  VARCHAR(255) NOT NULL,
    reason          VARCHAR(50)  NOT NULL,
    locked_until    DATETIME(6)  NOT NULL,
    created_at      DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_lockout_identity (identity_type, identity_value, locked_until)
);

-- Append-only audit trail: OTP issued, verify failed/succeeded, OTP locked, account locked,
-- token refreshed, logout. Never contains OTPs or tokens.
CREATE TABLE auth_audit_events (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    event_type      VARCHAR(40)  NOT NULL,
    auth_type       VARCHAR(30)  NULL,
    identity_type   VARCHAR(30)  NULL,
    identity_value  VARCHAR(255) NULL,
    user_id         CHAR(36)     NULL,
    challenge_id    CHAR(36)     NULL,
    session_id      CHAR(36)     NULL,
    reason          VARCHAR(100) NULL,
    ip_address      VARCHAR(45)  NULL,
    user_agent      VARCHAR(255) NULL,
    request_id      VARCHAR(64)  NULL,
    created_at      DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_audit_identity (identity_type, identity_value, created_at),
    INDEX idx_audit_user (user_id, created_at),
    INDEX idx_audit_event (event_type, created_at)
);

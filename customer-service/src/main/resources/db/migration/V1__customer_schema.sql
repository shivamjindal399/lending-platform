-- Customer Service schema (customer_db).

-- Exactly one customer per Auth user (UNIQUE user_id). The mobile is copied from the
-- verified Auth identity, never taken from client input.
-- PAN and DOB are encrypted (AES-256-GCM) at the application level. Because each encryption
-- uses a random IV, the ciphertext cannot be indexed, so PAN uniqueness is enforced on
-- pan_hash = HMAC-SHA256(PAN) with a key held outside the database (a "blind index").
CREATE TABLE customers (
    id              CHAR(36)     NOT NULL,
    user_id         CHAR(36)     NOT NULL,
    mobile          VARCHAR(15)  NOT NULL,
    full_name       VARCHAR(100) NOT NULL,
    dob_encrypted   VARCHAR(255) NOT NULL,
    gender          VARCHAR(10)  NOT NULL,
    email           VARCHAR(254) NOT NULL,
    pan_encrypted   VARCHAR(255) NOT NULL,
    pan_hash        CHAR(64)     NOT NULL,
    status          VARCHAR(20)  NOT NULL,          -- REGISTERED, KYC_PENDING, KYC_VERIFIED, KYC_REJECTED
    kyc_verified_at DATETIME(6)  NULL,
    version         BIGINT       NOT NULL,          -- optimistic locking: concurrent writes never silently overwrite
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_customer_user UNIQUE (user_id),
    CONSTRAINT uk_customer_pan_hash UNIQUE (pan_hash),
    INDEX idx_customer_status (status)
);

-- Several addresses per customer, by type, each with its source.
-- New types/sources (e.g. OFFICE, DIGILOCKER) are new values, not schema changes.
CREATE TABLE customer_addresses (
    id            CHAR(36)     NOT NULL,
    customer_id   CHAR(36)     NOT NULL,
    address_type  VARCHAR(20)  NOT NULL,            -- CURRENT, PERMANENT, KYC
    source        VARCHAR(20)  NOT NULL,            -- USER, CKYC, ...
    line1         VARCHAR(200) NOT NULL,
    line2         VARCHAR(200) NULL,
    city          VARCHAR(100) NOT NULL,
    state         VARCHAR(100) NOT NULL,
    pincode       CHAR(6)      NOT NULL,
    active        BOOLEAN      NOT NULL,            -- older versions of an address type are kept, not deleted
    created_at    DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_address_customer FOREIGN KEY (customer_id) REFERENCES customers (id),
    INDEX idx_address_customer_type (customer_id, address_type, active)
);

-- Full lifecycle history: from, to, who, when and why. event_id makes status events
-- from the KYC Service idempotent: a redelivered event hits the UNIQUE constraint path and is ignored.
CREATE TABLE customer_status_history (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    customer_id  CHAR(36)     NOT NULL,
    from_status  VARCHAR(20)  NULL,
    to_status    VARCHAR(20)  NOT NULL,
    changed_by   VARCHAR(100) NOT NULL,             -- e.g. kyc-service, customer
    reason       VARCHAR(255) NULL,
    event_id     VARCHAR(64)  NULL,
    created_at   DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_history_customer FOREIGN KEY (customer_id) REFERENCES customers (id),
    CONSTRAINT uk_history_event UNIQUE (event_id),
    INDEX idx_history_customer (customer_id, created_at)
);

-- Idempotency-Key support for registration. Stores only a reference to the created customer
-- (never the response body, which would copy PII into another table).
CREATE TABLE idempotency_keys (
    user_id          CHAR(36)    NOT NULL,
    idempotency_key  VARCHAR(100) NOT NULL,
    request_hash     CHAR(64)    NOT NULL,          -- detects the same key reused with a different body
    customer_id      CHAR(36)    NOT NULL,
    created_at       DATETIME(6) NOT NULL,
    PRIMARY KEY (user_id, idempotency_key)
);

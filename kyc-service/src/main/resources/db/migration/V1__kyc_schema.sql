-- KYC Service schema (kyc_db).
-- Multi-KYC rule: the KYC type is data (VARCHAR + a config row), and everything type-specific
-- (reference numbers, extracted data, match scores, documents) goes into generic columns / JSON.
-- Adding OKYC, DigiLocker, Video KYC or PAN verification = new config row + new code, no ALTER TABLE.

-- Per-type configuration held as data: provider, thresholds, retry policy, on/off switch.
CREATE TABLE kyc_type_config (
    kyc_type    VARCHAR(30) NOT NULL,               -- CKYC, OKYC, DIGILOCKER, VKYC, PAN_VERIFY
    provider    VARCHAR(50) NOT NULL,
    enabled     BOOLEAN     NOT NULL,
    config      JSON        NOT NULL,               -- e.g. {"nameMatchThreshold":0.85,"maxAttempts":3,...}
    updated_at  DATETIME(6) NOT NULL,
    PRIMARY KEY (kyc_type)
);

-- One KYC attempt. A customer can have many; the newest is the current result.
-- active_customer_id is filled only while IN_PROGRESS, and its UNIQUE index guarantees at most
-- one running attempt per customer, even if two initiate calls race.
CREATE TABLE kyc_requests (
    id                  CHAR(36)     NOT NULL,
    customer_id         CHAR(36)     NOT NULL,
    kyc_type            VARCHAR(30)  NOT NULL,
    status              VARCHAR(20)  NOT NULL,       -- IN_PROGRESS, VERIFIED, REJECTED, FAILED
    failure_code        VARCHAR(50)  NULL,           -- CKYC_NOT_FOUND, NAME_MISMATCH, DOB_MISMATCH, REGISTRY_UNAVAILABLE, ...
    failure_reason      VARCHAR(255) NULL,
    version             BIGINT       NOT NULL,
    created_at          DATETIME(6)  NOT NULL,
    updated_at          DATETIME(6)  NOT NULL,       -- also a heartbeat for crash recovery
    completed_at        DATETIME(6)  NULL,
    active_customer_id  CHAR(36) GENERATED ALWAYS AS (IF(status = 'IN_PROGRESS', customer_id, NULL)) STORED,
    PRIMARY KEY (id),
    CONSTRAINT uk_kyc_one_active_per_customer UNIQUE (active_customer_id),
    CONSTRAINT fk_kyc_request_type FOREIGN KEY (kyc_type) REFERENCES kyc_type_config (kyc_type),
    INDEX idx_kyc_customer_latest (customer_id, created_at),
    INDEX idx_kyc_status_updated (status, updated_at)
);

-- Each step of an attempt (SEARCH, DOWNLOAD, MATCH, ...), one row per try, with timings and errors.
CREATE TABLE kyc_request_steps (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    request_id     CHAR(36)     NOT NULL,
    step_name      VARCHAR(30)  NOT NULL,
    attempt        INT          NOT NULL,
    status         VARCHAR(20)  NOT NULL,            -- SUCCEEDED, FAILED
    started_at     DATETIME(6)  NOT NULL,
    finished_at    DATETIME(6)  NOT NULL,
    duration_ms    BIGINT       NOT NULL,
    error_code     VARCHAR(50)  NULL,
    error_message  VARCHAR(255) NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_step_request FOREIGN KEY (request_id) REFERENCES kyc_requests (id),
    INDEX idx_step_request (request_id, id)
);

-- Regulatory audit: every request/response exchanged with a provider. Payloads contain PII
-- (PAN, DOB, name, address), so they are stored AES-GCM encrypted.
CREATE TABLE kyc_provider_calls (
    id                    BIGINT       NOT NULL AUTO_INCREMENT,
    request_id            CHAR(36)     NOT NULL,
    provider              VARCHAR(50)  NOT NULL,
    operation             VARCHAR(30)  NOT NULL,     -- SEARCH, DOWNLOAD, ...
    request_payload_enc   TEXT         NOT NULL,
    response_payload_enc  TEXT         NULL,
    http_status           INT          NULL,
    outcome               VARCHAR(20)  NOT NULL,     -- SUCCESS, CLIENT_ERROR, SERVER_ERROR, TIMEOUT
    latency_ms            BIGINT       NOT NULL,
    created_at            DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_call_request FOREIGN KEY (request_id) REFERENCES kyc_requests (id),
    INDEX idx_call_request (request_id, id)
);

-- Outcome of an attempt. Type-specific data lives in JSON so new types fit without schema changes:
-- CKYC: reference = 14-digit CKYC number, scores = name + DOB; VKYC: face-match score; OKYC: XML ref.
CREATE TABLE kyc_results (
    request_id          CHAR(36)     NOT NULL,
    decision            VARCHAR(20)  NOT NULL,       -- VERIFIED, REJECTED, FAILED
    reference_number    VARCHAR(50)  NULL,
    match_scores        JSON         NULL,           -- {"name":0.97,"dob":1.0,"threshold":0.85}
    extracted_data_enc  TEXT         NULL,           -- encrypted JSON of what the provider returned
    created_at          DATETIME(6)  NOT NULL,
    PRIMARY KEY (request_id),
    CONSTRAINT fk_result_request FOREIGN KEY (request_id) REFERENCES kyc_requests (id)
);

-- Documents linked to an attempt (CKYC photo, OKYC XML, VKYC recording...). Only references, no blobs.
CREATE TABLE kyc_documents (
    id             CHAR(36)     NOT NULL,
    request_id     CHAR(36)     NOT NULL,
    document_type  VARCHAR(30)  NOT NULL,            -- PHOTO, AADHAAR_XML, VIDEO, ...
    storage_ref    VARCHAR(255) NOT NULL,
    created_at     DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_document_request FOREIGN KEY (request_id) REFERENCES kyc_requests (id),
    INDEX idx_document_request (request_id)
);

-- Transactional outbox: status events for Customer Service are written in the SAME transaction
-- as the KYC change, then delivered by a relay with retries (at-least-once; the consumer
-- de-duplicates by event id). This avoids losing a status update if Customer Service is down.
CREATE TABLE outbox_events (
    id               CHAR(36)     NOT NULL,          -- also the event id the consumer de-duplicates on
    aggregate_type   VARCHAR(30)  NOT NULL,          -- CUSTOMER
    aggregate_id     CHAR(36)     NOT NULL,          -- customer id: events of one aggregate are sent in order
    event_type       VARCHAR(50)  NOT NULL,          -- CUSTOMER_STATUS_CHANGED
    payload          JSON         NOT NULL,
    status           VARCHAR(20)  NOT NULL,          -- PENDING, SENT, DEAD
    attempts         INT          NOT NULL,
    next_attempt_at  DATETIME(6)  NOT NULL,
    last_error       VARCHAR(255) NULL,
    created_at       DATETIME(6)  NOT NULL,
    sent_at          DATETIME(6)  NULL,
    PRIMARY KEY (id),
    INDEX idx_outbox_pending (status, next_attempt_at, created_at)
);

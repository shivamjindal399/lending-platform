-- BFF schema (bff_db): public APIs are configuration, not code.
-- A new API = a new api_routes row (+ its rules). A new check = a new rule class + route_rules rows.

-- Where downstream services live. base_url is environment-specific, so it comes from a Flyway placeholder.
CREATE TABLE downstream_services (
    name                VARCHAR(50)  NOT NULL,       -- also the audience of the service token sent to it
    base_url            VARCHAR(255) NOT NULL,
    default_timeout_ms  INT          NOT NULL,
    PRIMARY KEY (name)
);

-- One public endpoint and where it goes.
-- Paths are templates: {name} in public_path is captured; downstream_path can use those
-- plus {userId}, {sessionId}, {customerId} filled in by the rules.
CREATE TABLE api_routes (
    id                 BIGINT       NOT NULL AUTO_INCREMENT,
    http_method        VARCHAR(10)  NOT NULL,
    public_path        VARCHAR(200) NOT NULL,        -- /v1/kyc/{type}/initiate
    service_name       VARCHAR(50)  NOT NULL,
    downstream_method  VARCHAR(10)  NOT NULL,
    downstream_path    VARCHAR(255) NOT NULL,        -- /internal/kyc/{type}/initiate
    timeout_ms         INT          NULL,            -- NULL = the service default
    enabled            BOOLEAN      NOT NULL,
    description        VARCHAR(255) NULL,
    created_at         DATETIME(6)  NOT NULL,
    updated_at         DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_route_method_path UNIQUE (http_method, public_path),
    CONSTRAINT fk_route_service FOREIGN KEY (service_name) REFERENCES downstream_services (name)
);

-- Ordered checks applied to a route before (and after) it is forwarded.
CREATE TABLE route_rules (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    route_id    BIGINT       NOT NULL,
    rule_order  INT          NOT NULL,
    rule_type   VARCHAR(30)  NOT NULL,               -- AUTH_REQUIRED, RESOLVE_CUSTOMER, CUSTOMER_STATUS, RATE_LIMIT
    params      JSON         NOT NULL,
    enabled     BOOLEAN      NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_rule_order UNIQUE (route_id, rule_order),
    CONSTRAINT fk_rule_route FOREIGN KEY (route_id) REFERENCES api_routes (id)
);

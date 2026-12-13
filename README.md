# Lending Platform: onboarding microservices

Four Java services plus mock providers: a customer logs in with a mobile OTP, registers, and completes
CKYC. Everything starts with one command.

| Service | Port (host) | Responsibility | Database |
|---|---|---|---|
| **bff-service** | 8080 (public) | Only public entry point. Routes and rules are data in `bff_db`. Verifies tokens, resolves the customer, rate limits, forwards calls. | `bff_db` + Redis |
| **auth-service** | 8081 (internal) | OTP login, users and identities, sessions, access/refresh tokens, lockout, audit, JWKS | `auth_db` |
| **customer-service** | 8082 (internal) | Registration, profile, addresses, lifecycle status (REGISTERED → KYC_*) | `customer_db` |
| **kyc-service** | 8083 (internal) | KYC verification (CKYC today, built for more types), provider audit, outbox to Customer | `kyc_db` |
| **mock-providers** | 8090 (internal) | Fake SMS gateway and CKYC (CERSAI) registry with scenario PANs | in memory |
| MySQL 8.4 / Redis 7 | 3306 / 6379 | One MySQL server with **one schema and one DB user per service** | |

Stack: Java 25, Spring Boot 4.2, Spring Data JPA (JDBC in the BFF), Flyway, MySQL 8.4, Redis 7,
Nimbus JOSE (JWT), Testcontainers, WireMock, Docker Compose, Postman/Newman.

**Contents:** [Quick start](#quick-start) · [Architecture](#architecture) · [Journey](#end-to-end-journey) ·
[Design note](#design-note) · [Data model (ER + DDL)](#data-model-er-diagrams-and-ddl) ·
[MySQL and Redis](#connecting-to-mysql-and-redis) · [Test data](#test-data) · [Tests](#tests) ·
[Postman / Newman](#postman-and-newman) · [Adding things](#extending-the-platform) ·
[Assumptions and cuts](#assumptions-and-what-was-cut) · [Commit history](#commit-history)

---

## Quick start

Needs only Docker (Docker Desktop, or Colima/Engine with the compose and buildx plugins), about 4 GB RAM
for Docker and a few GB of disk.

```bash
./start.sh          # builds all images, starts everything, waits until every service is healthy (~1 min warm, longer on first build)
./run-e2e.sh        # runs every Postman collection with Newman in Docker (e2e journey first)
./run-tests.sh      # runs all unit + integration tests inside a JDK 25 container
./stop.sh           # stops everything and DELETES all data (containers, network, volumes)
```

- Public API: http://localhost:8080 · Swagger UI: http://localhost:8080/swagger-ui.html (static `openapi.yaml`)
- Health: `GET /actuator/health` on every service (DB and Redis included); Docker healthchecks use it.
- `start.sh` copies `.env.example` to `.env` on first run. **`.env.example` holds dev-only keys and
  passwords, committed on purpose so the stack works out of the box.** Real environments inject secrets
  from a secret manager. Nothing in it is used anywhere else.
- Internal ports (8081-8083, 8090, 3306, 6379) are bound to `127.0.0.1` only, for evaluation and debugging.
  In production only the BFF would be reachable.

---

## Architecture

```mermaid
flowchart LR
    client([Mobile / Web app])
    subgraph public[" "]
        bff[BFF service<br/>routes + rules from bff_db]
    end
    subgraph internal["Internal network (every call carries a signed service token)"]
        auth[Auth service]
        cust[Customer service]
        kyc[KYC service]
        mock[Mock providers<br/>SMS + CERSAI]
    end
    redis[(Redis<br/>routes, sessions,<br/>customers, rate limits)]
    subgraph mysql["MySQL: one schema + one user per service"]
        bffdb[(bff_db)]
        authdb[(auth_db)]
        custdb[(customer_db)]
        kycdb[(kyc_db)]
    end

    client -- "HTTPS /v1/** + access JWT" --> bff
    bff -- JWKS once, introspect on cache miss --> auth
    bff --> cust
    bff --> kyc
    bff --- redis
    bff --- bffdb
    auth -- send OTP --> mock
    auth --- authdb
    cust --- custdb
    kyc -- "search / download (retried)" --> mock
    kyc -- "kyc-profile + status events via outbox" --> cust
    kyc --- kycdb
```

- **Database per service.** Each service owns its schema and DB user (`auth_svc` cannot even `USE customer_db`).
  No cross-schema joins; services share data only through APIs.
- **One public door.** Clients only talk to the BFF. Identity headers (`X-User-Id`, `X-Customer-Id`...) are
  built by the BFF from the verified token; anything a client sends in those headers is ignored.
- **Uniform response envelope** from every service:
  `{"success": true, "data": {...}, "error": null, "requestId": "..."}` or
  `{"success": false, "data": null, "error": {"code": "OTP_INVALID", "message": "..."}, "requestId": "..."}`.
  Error codes are enums with their HTTP status; a global handler means no stack trace ever leaves a service.

---

## End-to-end journey

```mermaid
sequenceDiagram
    autonumber
    actor U as App
    participant B as BFF
    participant R as Redis
    participant A as Auth
    participant S as Mock SMS
    participant C as Customer
    participant K as KYC
    participant X as Mock CERSAI

    U->>B: POST /v1/auth/otp/send {mobile}
    B->>R: RATE_LIMIT INCR bff:rl:1:body.mobile:{hash}
    B->>A: POST /internal/auth/initiate?authType=MOBILE_OTP
    A->>S: send SMS (OTP stored only as HMAC hash)
    B-->>U: 200 {challengeId, expiresAt}
    U->>B: POST /v1/auth/otp/verify {mobile, otp}
    B->>A: verify
    A-->>B: user + session + access JWT (15 min) + refresh token (30 d)
    B-->>U: 200 tokens

    U->>B: POST /v1/kyc/ckyc/initiate (not registered yet)
    B->>B: AUTH_REQUIRED: verify JWT locally (JWKS), session active? (Redis, else Auth introspect)
    B->>C: RESOLVE_CUSTOMER: GET /internal/customers/by-user/{userId} → 404
    B-->>U: 403 CUSTOMER_NOT_REGISTERED (KYC never called)

    U->>B: POST /v1/customers/register (+ Idempotency-Key)
    B->>C: POST /internal/customers  [X-User-Id, X-User-Mobile from the token/session]
    B-->>U: 201 REGISTERED (PAN masked, PAN/DOB encrypted at rest)

    U->>B: POST /v1/kyc/ckyc/initiate
    B->>B: CUSTOMER_STATUS: REGISTERED or KYC_REJECTED only
    B->>K: POST /internal/kyc/ckyc/initiate [X-Customer-Id]
    K->>C: GET kyc-profile (unmasked name, DOB, PAN)
    K->>K: one tx: kyc_request IN_PROGRESS + outbox "KYC_PENDING"
    K-->>U: 202 IN_PROGRESS
    par background worker
        K->>X: SEARCH (PAN + DOB), retried on timeout/5xx
        K->>X: DOWNLOAD (CKYC record)
        K->>K: MATCH name (Jaro-Winkler ≥ 0.85) + DOB exact → VERIFIED
        K->>K: one tx: result + outbox "KYC_VERIFIED + KYC address"
    and outbox relay (in order, at-least-once)
        K->>C: PUT /internal/customers/{id}/status KYC_PENDING, then KYC_VERIFIED
    end
    U->>B: GET /v1/kyc/status (poll)
    B-->>U: VERIFIED (steps, masked CKYC number, match scores)
    U->>B: GET /v1/customers/me
    B-->>U: KYC_VERIFIED + addresses incl. type KYC, source CKYC
```

---

## Design note

### 1. Service boundaries
- **Auth** knows *who is logging in*: identities, OTPs, sessions, tokens. It knows nothing about customers.
- **Customer** knows *the customer*: profile, addresses, lifecycle status. It is the only writer of status.
- **KYC** knows *verifications*: attempts, steps, provider calls, results. It tells Customer about outcomes
  but never writes Customer's data.
- **BFF** knows *the public API*: which URL goes where and which checks apply. It holds no business data.

The user (Auth) and the customer (Customer) are separate on purpose: a user exists after the first OTP,
a customer only after registration, and other products could use the same login later.

### 2. Login, tokens and sessions
- OTP: 6 digits, 5 min, 3 attempts, 30 s resend cooldown. Stored as `HMAC(challengeId:otp)`, never in clear.
  A failed attempt is committed even though the request fails (`noRollbackFor`), and the challenge row is
  locked (`SELECT ... FOR UPDATE`), so parallel guesses cannot bypass the attempt limit.
- 3 locked OTPs in 1 hour lock the mobile for 30 minutes (`auth_lockouts`). Every step is written to
  `auth_audit_events` with the request id.
- **Sessions live in MySQL (source of truth); Redis is only a cache in the BFF.** Refresh tokens last 30 days,
  must be revocable per device and auditable. Redis can lose data, and that must never un-revoke a session.
- Access token: ES256 JWT, 15 min (`sub`=userId, `sid`=sessionId, `token_use`=access, `aud`=lending-app).
  Refresh token: opaque random value, only its hash stored, **rotated on every use** (the old one stops working).
- **Hybrid validation in the BFF:** the signature, issuer, audience and expiry are checked locally with Auth's
  public key (JWKS, cached), so forged or expired tokens cost no network call. Then "is the session still
  active?" is read from Redis (`bff:session:{sid}`, 60 s) or, on a miss, from Auth's introspect endpoint.
  Logout through the BFF evicts the cache entry, so logout is immediate.
  If Auth is down and nothing is cached, protected calls fail (fail closed).
- Login methods are a **strategy** (`AuthMethod`: `initiate` / `verify`) chosen by `authType`;
  `auth_credentials` is already there for MPIN/password/biometric.

### 3. Service-to-service authentication
**Choice: short-lived signed service tokens + a per-caller allow-list.** The caller signs an ES256 JWT
(`iss` = caller, `aud` = target service, 60 s lifetime, unique `jti`) and sends it as `Authorization: Bearer`.
The receiver checks the signature with the caller's public key, the audience, the expiry, and then its
allow-list (`"POST /internal/customers"`, `"PUT /internal/customers/*/status"`...). Failures: 401
`SERVICE_UNAUTHORIZED`, 403 `SERVICE_FORBIDDEN`.

| Option | For | Against |
|---|---|---|
| Shared secret header | trivial | one leaked value opens every service forever; no caller identity; rotation touches everyone |
| mTLS | strongest transport identity, standard in a service mesh | certificate authority, issuing and rotation: heavy for a compose setup; still needs authorisation on top |
| **Signed short-lived token** (chosen) | caller identity in every call, no shared secret (receivers hold only public keys), a leaked token works for ~1 min against one service, least privilege via allow-list | needs clock sync and key distribution |

Only callers hold a private key (BFF, KYC, and `dev-tester` for Postman in dev only). In production I would
add mTLS from a mesh for the transport and keep the tokens for application-level authorisation.

### 4. Config-driven BFF
One catch-all controller handles `/v1/**`: **find route → run rules → forward → after-rules → return**.
Routes (`api_routes`), their ordered rules (`route_rules`, JSON params) and downstream services are data in
`bff_db`, cached in Redis (`bff:routes`, 5 min). Rules are classes implementing `GatewayRule`:

| Rule | Params | Effect |
|---|---|---|
| `AUTH_REQUIRED` | `{}` / `{"endsSession": true}` | JWT + session check, sets user context; logout evicts the session cache |
| `RESOLVE_CUSTOMER` | `{"required": true}` | userId → customerId + status (cached 30 s, "not found" never cached); 403 `CUSTOMER_NOT_REGISTERED` |
| `CUSTOMER_STATUS` | `{"allowed": ["REGISTERED","KYC_REJECTED"]}` | 403 `INVALID_CUSTOMER_STATE` |
| `RATE_LIMIT` | `{"keySource": "body.mobile", "limit": 3, "windowSeconds": 600}` | Redis fixed window, 429 `RATE_LIMITED` |

A new public API is a row (via `POST /internal/admin/routes`), live after a cache refresh, **no redeploy**.
An unknown rule type fails the request (fail closed) instead of silently skipping a check.

### 5. KYC: asynchronous, with a transactional outbox
Registry calls are slow and flaky, so initiate returns **202 IN_PROGRESS** at once and a background worker
(virtual threads) runs the flow; the client polls `/v1/kyc/status`.
- **Strategy per KYC type** (`KycFlow`). `CkycFlow` = SEARCH → DOWNLOAD → MATCH → decision. Retries, step
  timing (`kyc_request_steps`), encrypted provider audit (`kyc_provider_calls`), results and notification
  are shared by all types.
- **Decision:** no record → REJECTED `CKYC_NOT_FOUND`; DOB differs → `DOB_MISMATCH`; name similarity
  (Jaro-Winkler after normalising case, accents, titles and word order) below the threshold from
  `kyc_type_config` (0.85) → `NAME_MISMATCH`; else VERIFIED. Registry still failing after retries → **FAILED**,
  and the customer goes back to REGISTERED: not the customer's fault, they can simply retry.
- **One running attempt per customer**, enforced by the DB: a generated column `active_customer_id`
  (customer id only while IN_PROGRESS) with a UNIQUE index stops two racing initiates.
- **Outbox instead of calling Customer directly:** the status event is written in the same transaction as the
  KYC change, then a relay delivers it (every second, and right after a decision). If Customer is down
  nothing is lost; events are retried with backoff (2 s … 5 min), **in order per customer**, and Customer
  ignores an `eventId` it has already applied (at-least-once + idempotent consumer = effectively once).
  An event Customer rejects for good (e.g. invalid transition) is parked as `DEAD` for a human.
- A recovery job re-runs requests with no heartbeat for 2 minutes (e.g. after a crash).

### 6. Consistency and concurrency
- Registration: `Idempotency-Key` per user (same key + same body → the same customer, 200; different body → 422).
  One customer per user and one customer per PAN (UNIQUE on an HMAC "blind index" of the PAN, because the
  PAN itself is encrypted with a random IV).
- Profile updates: optimistic locking with `@Version`; the client sends the `version` it read
  (stale → 409 `VERSION_CONFLICT`). Name/DOB/PAN are locked while KYC is pending or verified.
- Status changes go through a state machine (`CustomerStatus.canMoveTo`) and are recorded in
  `customer_status_history`.

### 7. Resilience
- **Timeouts everywhere:** BFF connect 1 s + per-route read timeout (default 3 s, OTP send 5 s);
  Auth→SMS 1 s/3 s; KYC→CERSAI and KYC→Customer 1 s/3 s; Redis 500 ms; DB connection 3 s.
- **Retries only where repeating is safe:** BFF retries GETs once (on timeout, connection error, 502-504);
  KYC retries registry SEARCH/DOWNLOAD (reads) 3 attempts with 0.5 s / 1 s backoff, only for transient errors;
  the outbox retries status events (idempotent by eventId). **SMS sending is never retried** (it is not
  idempotent; the user can resend after the cooldown). POST/PATCH through the BFF are never retried.
- Redis failures never break requests: caches degrade to the source of truth; rate limiting fails open (logged),
  while Auth's own resend cooldown still applies.
- Downstream answers that are not our envelope (HTML error page, stack trace) and internal service-auth
  failures become a generic 502, so internals never leak.

### 8. Security and PII
- At rest: customer PAN and DOB, KYC provider payloads and extracted data are **AES-256-GCM** encrypted
  (random IV per value, JPA converters). OTPs, refresh tokens and PAN uniqueness use **HMAC-SHA256** hashes.
- In responses: PAN masked (`XXXXX1234X`), CKYC number masked (last 4 digits).
- In logs: code never logs OTP, PAN, DOB or tokens (records override `toString`), and a logback masking
  decorator hides any PAN, JWT or mobile-number pattern that slips through (tested by `LogMaskingTest`).
- Rate limit keys hash the mobile, so Redis holds no mobile numbers in keys.
- Containers run as a non-root user; DB users are limited to their own schema; Redis has a password.

### 9. Observability
- JSON logs (logstash encoder), one object per line, with `service` and `requestId` on every line.
  `X-Request-Id` is accepted from the client (if it looks safe) or generated, returned on the response,
  forwarded to every downstream call, carried into KYC's background threads, and stored in audit rows.
- Health endpoints with DB/Redis indicators, used by Docker healthchecks and `start.sh --wait`.

### 10. Scaling notes
Services are stateless (sessions in MySQL, caches in Redis), so they scale horizontally behind a load balancer.
With several KYC instances the relay would claim outbox rows with `SELECT ... FOR UPDATE SKIP LOCKED` or move to
a broker (Kafka/SQS: the outbox table stays the same, only the relay changes); the stuck-request recovery would
take a lease the same way.

---

## Data model (ER diagrams and DDL)

The DDL is in the Flyway migrations, applied automatically at startup:

| Schema | DDL |
|---|---|
| `auth_db` | [`auth-service/.../V1__auth_schema.sql`](auth-service/src/main/resources/db/migration/V1__auth_schema.sql) |
| `customer_db` | [`customer-service/.../V1__customer_schema.sql`](customer-service/src/main/resources/db/migration/V1__customer_schema.sql) |
| `kyc_db` | [`V1__kyc_schema.sql`](kyc-service/src/main/resources/db/migration/V1__kyc_schema.sql), [`V2__seed_kyc_types.sql`](kyc-service/src/main/resources/db/migration/V2__seed_kyc_types.sql) |
| `bff_db` | [`V1__bff_schema.sql`](bff-service/src/main/resources/db/migration/V1__bff_schema.sql), [`V2__seed_routes.sql`](bff-service/src/main/resources/db/migration/V2__seed_routes.sql), [`V3__relax_ip_rate_limits.sql`](bff-service/src/main/resources/db/migration/V3__relax_ip_rate_limits.sql) |

Schemas and users are created by [`docker/mysql/01-create-schemas.sh`](docker/mysql/01-create-schemas.sh).

### auth_db
```mermaid
erDiagram
    users ||--o{ auth_identities : "has (mobile, later email...)"
    users ||--o{ auth_credentials : "has (MPIN, password... future)"
    users ||--o{ auth_sessions : "logs in as"
    users {
        char36 id PK
        varchar status
    }
    auth_identities {
        char36 id PK
        char36 user_id FK
        varchar identity_type "UNIQUE with value"
        varchar identity_value
    }
    auth_credentials {
        char36 id PK
        char36 user_id FK
        varchar auth_type
        varchar secret_hash
        json metadata
    }
    auth_challenges {
        char36 id PK
        varchar auth_type
        varchar identity_value
        char64 secret_hash "HMAC of the OTP"
        varchar status "PENDING VERIFIED EXPIRED LOCKED SUPERSEDED SEND_FAILED"
        int attempt_count
        datetime expires_at
    }
    auth_sessions {
        char36 id PK
        char36 user_id FK
        char64 refresh_token_hash UK
        varchar status "ACTIVE REVOKED"
        datetime expires_at
    }
    auth_lockouts {
        bigint id PK
        varchar identity_value
        datetime locked_until
    }
    auth_audit_events {
        bigint id PK
        varchar event_type
        char36 user_id
        char36 session_id
        varchar request_id
    }
```

### customer_db
```mermaid
erDiagram
    customers ||--o{ customer_addresses : has
    customers ||--o{ customer_status_history : "status changes"
    customers ||--o{ idempotency_keys : "created by"
    customers {
        char36 id PK
        char36 user_id UK "from Auth"
        varchar mobile
        varchar full_name
        varchar dob_encrypted "AES-GCM"
        varchar pan_encrypted "AES-GCM"
        char64 pan_hash UK "HMAC blind index"
        varchar status "REGISTERED KYC_PENDING KYC_VERIFIED KYC_REJECTED"
        bigint version "optimistic lock"
    }
    customer_addresses {
        char36 id PK
        char36 customer_id FK
        varchar address_type "CURRENT PERMANENT KYC"
        varchar source "USER CKYC"
        boolean active
    }
    customer_status_history {
        bigint id PK
        char36 customer_id FK
        varchar from_status
        varchar to_status
        varchar changed_by "caller service"
        varchar event_id UK "dedupe of KYC events"
    }
    idempotency_keys {
        char36 user_id PK
        varchar idempotency_key PK
        char64 request_hash
        char36 customer_id
    }
```

### kyc_db
```mermaid
erDiagram
    kyc_type_config ||--o{ kyc_requests : "type of"
    kyc_requests ||--o{ kyc_request_steps : "steps"
    kyc_requests ||--o{ kyc_provider_calls : "provider audit"
    kyc_requests ||--o| kyc_results : "outcome"
    kyc_requests ||--o{ kyc_documents : "documents"
    kyc_type_config {
        varchar kyc_type PK "CKYC OKYC VKYC DIGILOCKER"
        varchar provider
        boolean enabled
        json config "threshold, retries"
    }
    kyc_requests {
        char36 id PK
        char36 customer_id
        varchar kyc_type FK
        varchar status "IN_PROGRESS VERIFIED REJECTED FAILED"
        varchar failure_code
        char36 active_customer_id UK "generated: one IN_PROGRESS per customer"
    }
    kyc_request_steps {
        bigint id PK
        char36 request_id FK
        varchar step_name
        int attempt
        bigint duration_ms
    }
    kyc_provider_calls {
        bigint id PK
        char36 request_id FK
        varchar operation
        text request_payload_enc "AES-GCM"
        text response_payload_enc "AES-GCM"
        varchar outcome
    }
    kyc_results {
        char36 request_id PK
        varchar decision
        varchar reference_number "CKYC number"
        json match_scores
        text extracted_data_enc "AES-GCM"
    }
    kyc_documents {
        char36 id PK
        char36 request_id FK
        varchar document_type
        varchar storage_ref
    }
    outbox_events {
        char36 id PK "= eventId"
        char36 aggregate_id "customer id"
        json payload
        varchar status "PENDING SENT DEAD"
        int attempts
        datetime next_attempt_at
    }
```
New KYC types need no schema change: type-specific data goes to `config`, `reference_number`,
`match_scores` and `extracted_data_enc`.

### bff_db
```mermaid
erDiagram
    downstream_services ||--o{ api_routes : "serves"
    api_routes ||--o{ route_rules : "ordered checks"
    downstream_services {
        varchar name PK "also the service-token audience"
        varchar base_url
        int default_timeout_ms
    }
    api_routes {
        bigint id PK
        varchar http_method "UNIQUE with public_path"
        varchar public_path "/v1/kyc/{type}/initiate"
        varchar service_name FK
        varchar downstream_path "/internal/kyc/{type}/initiate"
        int timeout_ms
        boolean enabled
    }
    route_rules {
        bigint id PK
        bigint route_id FK
        int rule_order "UNIQUE per route"
        varchar rule_type
        json params
    }
```

---

## Connecting to MySQL and Redis

Credentials are in `.env` (dev values from `.env.example`).

```bash
# MySQL as root (all schemas)
docker compose exec mysql mysql -uroot -proot_dev_pw

# MySQL as a service user (sees only its own schema); same from a host client on 127.0.0.1:3306
docker compose exec mysql mysql -uauth_svc     -pauth_dev_pw     auth_db
docker compose exec mysql mysql -ucustomer_svc -pcustomer_dev_pw customer_db
docker compose exec mysql mysql -ukyc_svc      -pkyc_dev_pw      kyc_db
docker compose exec mysql mysql -ubff_svc      -pbff_dev_pw      bff_db

# Redis
docker compose exec redis redis-cli -a redis_dev_pw --no-auth-warning
> SCAN 0 MATCH bff:* COUNT 100
> TTL bff:routes
```

Useful queries:
```sql
SELECT event_type, reason, request_id, created_at FROM auth_db.auth_audit_events ORDER BY id DESC LIMIT 20;
SELECT id, status, pan_hash, LEFT(pan_encrypted, 20) FROM customer_db.customers;      -- PAN only encrypted
SELECT step_name, attempt, status, duration_ms, error_code FROM kyc_db.kyc_request_steps ORDER BY id DESC LIMIT 20;
SELECT event_type, status, attempts, payload FROM kyc_db.outbox_events ORDER BY created_at DESC LIMIT 10;
SELECT id, http_method, public_path, downstream_path, enabled FROM bff_db.api_routes;
```

### Redis key patterns (BFF only)

| Key | Value | TTL | Invalidation |
|---|---|---|---|
| `bff:routes` | all enabled routes + rules + downstream services (JSON) | 5 min | admin add / enable / refresh evicts it |
| `bff:session:{sessionId}` | `{active, userId, mobile}` from Auth introspect | 60 s | evicted on logout through the BFF |
| `bff:customer:{userId}` | `{customerId, status}`; "not registered" is never cached | 30 s | evicted after any successful write by that user |
| `bff:rl:{routeId}:{keySource}:{sha256(key)}` | request counter (fixed window) | the rule's window (e.g. 600 s) | expires |

---

## Test data

**Mobiles:** any valid Indian mobile (`[6-9]` + 9 digits) works and creates a user on first login.
Read the OTP with `GET http://localhost:8090/mock/sms/latest?mobile=<mobile>` (dev-only endpoint).

| Mobile | Use |
|---|---|
| `9000000001` | happy path |
| `9000000002` | 3 wrong OTPs → 423 `OTP_LOCKED` (3 locked OTPs in 1 h → `ACCOUNT_LOCKED` for 30 min) |
| `9000000003` | 4 sends in 10 min → 2nd/3rd 429 `OTP_RESEND_COOLDOWN` (Auth), 4th 429 `RATE_LIMITED` (BFF) |
| `9999999999` | SMS gateway answers 503 → 502 `SMS_SEND_FAILED` |

**PANs (mock CKYC registry).** Register with the name and DOB shown to get the outcome. A PAN of the same
*family* (same 5 letters and last letter, any 4 digits, e.g. `ABCDE0007F`) behaves the same, because PAN is
unique per customer and the Postman runs need a fresh one each time.

| PAN | Registry record | Register with | KYC result | Customer status |
|---|---|---|---|---|
| `ABCDE1234F` | RAHUL SHARMA, 1990-05-15, Bengaluru 560038 | Rahul Sharma, 1990-05-15 | VERIFIED | KYC_VERIFIED + KYC address |
| `ABCDE1234F` | same | Rahul Sharma, any other DOB | REJECTED `DOB_MISMATCH` | KYC_REJECTED |
| `LMNOP2345Q` | ANITA DESAI, 1992-08-21 | any other name, 1992-08-21 | REJECTED `NAME_MISMATCH` | KYC_REJECTED |
| `PQRSX5678K` | not in registry | anything | REJECTED `CKYC_NOT_FOUND` | KYC_REJECTED |
| `FLAKY1111F` | NEHA GUPTA, 1995-03-20; registry fails twice, then answers | Neha Gupta, 1995-03-20 | VERIFIED after retries (see steps) | KYC_VERIFIED |
| `ERROR0000E` | registry always 500 | anything | FAILED `REGISTRY_UNAVAILABLE` (3 attempts) | back to REGISTERED |
| `TIMEO9999T` | registry hangs 15 s (> 3 s timeout) | anything | FAILED after ~10 s | back to REGISTERED |
| any other | not in registry | anything | REJECTED `CKYC_NOT_FOUND` | KYC_REJECTED |

Age must be 18-65 on registration (`NOT_ELIGIBLE_AGE` 422 otherwise).

---

## Tests

| Module | Unit tests (examples) | Integration test (real MySQL/Redis via Testcontainers, HTTP fakes via WireMock) |
|---|---|---|
| common | AES-GCM, HMAC, PII masking, service token issue/verify, allow-list, log masking | – |
| auth-service | OTP rules (expiry, attempts, cooldown, lock), lockout, auth method registry, token service | `AuthFlowIntegrationTest`: full OTP login, refresh rotation, logout, introspect, service auth |
| customer-service | status state machine, age eligibility, request validation | `CustomerIntegrationTest`: encryption at rest, idempotency, PAN uniqueness, idempotent KYC events, optimistic locking, allow-list |
| kyc-service | name matcher, decision rule, retry runner, outbox ordering | `KycFlowIntegrationTest`: VERIFIED / NOT_FOUND / NAME_MISMATCH / FAILED / timeout, one active request, encrypted audit |
| bff-service | route matching, path templates, rule engine, customer-status rule, JWT verifier | `BffIntegrationTest`: rate limit, token errors, BFF rule before registration, header spoofing, logout, runtime route, error masking + GET retry |
| mock-providers | registry scenarios | – |

149 tests in total. Run them with `./run-tests.sh` (only Docker needed) or `mvn test` with JDK 25.

---

## Postman and Newman

`postman/` holds one collection per service, the e2e journey, and an environment:

| Collection | What it shows |
|---|---|
| `e2e-journey` | the assignment journey (send OTP → verify → KYC blocked before registration → register → KYC → poll → profile with KYC address), the new `/v1/kyc/history` route added at runtime, and the negative cases: 3 wrong OTPs → locked, OTP rate limit → 429, expired token → 401, logout → 401, PAN not found / name mismatch → REJECTED, registry errors → FAILED |
| `bff-public` | every public endpoint once, plus the route admin API |
| `auth-internal`, `customer-internal`, `kyc-internal` | the internal APIs called directly |
| `local.postman_environment.json` | base URLs (localhost), poll settings, the dev-only `dev-tester` signing key |

- Tokens and ids flow between requests through collection variables; the OTP is read from the mock SMS
  gateway; KYC status is polled with `postman.setNextRequest` until it leaves IN_PROGRESS.
- Internal calls use Postman's native **JWT Bearer** auth (ES256) to sign a fresh 60 s service token as
  `dev-tester`, which is on the internal allow-lists only in this dev setup.
- Every run uses random mobiles and PANs, so collections can be re-run on the same stack.
- `./run-e2e.sh` runs them with the `postman/newman` Docker image on the compose network
  (`./run-e2e.sh e2e` for just the journey); JUnit reports go to `./newman/`. Postman app users import the
  collections and the environment and run them against localhost.

---

## Extending the platform

- **New login method** (e.g. MPIN): implement `AuthMethod` (`type()`, `initiate()`, `verify()`), store its
  secret in `auth_credentials`. `AuthMethodRegistry` picks it up; the BFF gets a route with
  `?authType=MPIN` in its downstream path. No schema change.
- **New KYC type** (e.g. OKYC): implement `KycFlow` with its steps (reuse `StepRunner` for retries and step
  records, the auditor for provider calls), and enable its `kyc_type_config` row. `/v1/kyc/okyc/initiate`
  already routes there. No schema change.
- **New public API:** `POST /internal/admin/routes` (or an `api_routes` row + refresh). No BFF redeploy.
- **New gateway check:** a `GatewayRule` class plus `route_rules` rows.

---

## Assumptions and what was cut

**Assumptions**
- Indian mobile numbers only; one mobile = one user; one user = at most one customer.
- CKYC matching: DOB must match exactly, name fuzzily; the KYC address is the registry's permanent address.
- A FAILED KYC (registry unavailable) is not held against the customer: they return to REGISTERED and can retry.
  REJECTED customers can retry too (e.g. after fixing their details, which unlocks for KYC_REJECTED).
- Mobile numbers are stored in clear (needed for login lookup and SMS); they are masked in logs.
- Client IP for rate limiting is the TCP peer address (no load balancer in front, so `X-Forwarded-For` is not trusted).

**Cut or simplified (and what I would do next)**
- One instance of each service: the outbox relay uses an in-process lock. Next: `FOR UPDATE SKIP LOCKED`
  claiming, or a broker.
- Refresh token reuse is rejected, but reuse does not yet revoke the whole session (token-family reuse detection).
- Keys come from `.env`; no key rotation flow (JWKS already supports several keys by `kid`). Next: a secret
  manager / KMS, envelope encryption for PII keys.
- No TLS inside the compose network; no mTLS. Next: a service mesh for mTLS, keep the service tokens.
- Fixed-window rate limiting (a sliding window or token bucket smooths the window edges).
- Request-id correlation only; no metrics/tracing. Next: Micrometer + Prometheus, OpenTelemetry traces.
- Documents are references only (no file storage); the CKYC photo is not downloaded.
- No consent capture, data-retention jobs or right-to-erasure flows (needed for DPDP compliance).
- OpenAPI is hand-written for the seeded routes (routes are dynamic), not generated.

---

## Commit history

One commit per step, in build order (`git log --reverse` shows the full messages):

1. `chore: initialize repository`
2. `build: scaffold Maven project, common module and Docker infrastructure`
3. `feat(common): signed short-lived service tokens with per-caller allow-list`
4. `feat(auth): mobile OTP login with sessions, tokens and lockout`
5. `feat(mock): CKYC (CERSAI) registry mock with scenario PANs`
6. `feat(customer): registration, profile and lifecycle status service`
7. `feat(kyc): CKYC verification service with async flow and outbox`
8. `feat(bff): config-driven public gateway with rules and caching`
9. `feat(postman): collections per service, e2e journey and Newman runner`
10. `docs: README with architecture, journey, design note and data model`

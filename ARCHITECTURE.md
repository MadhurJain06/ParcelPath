# ParcelPath Architecture

## Finalized scope

The system uses four business microservices, REST communication, and three separate infrastructure applications. A single local PostgreSQL container hosts four isolated service databases. The approved baseline is Java 21, Spring Boot 4.1.3, and Spring Cloud 2025.1.5, which is compatible with Boot 4.1.x. There is no broker, cache, orchestration platform, or external notification provider in the initial system.

## Logical architecture

```mermaid
flowchart LR
  Student[Student client] --> GW[API Gateway]
  Staff[Receptionist / Admin client] --> GW
  GW -->|auth and users| US[User Service]
  GW -->|parcels, ready, history, public pickup APIs| PS[Parcel Service]
  GW -->|notification reads| NS[Notification Service]
  PS -->|internal REST: eligibility, issue, verify| PUS[Pickup Service]
  PS -->|durable outbox dispatch / REST retry| NS
  subgraph PG[Single local PostgreSQL container]
    UDB[(parcelpath_users)]
    PDB[(parcelpath_parcels)]
    PUDB[(parcelpath_pickups)]
    NDB[(parcelpath_notifications)]
  end
  US --> UDB
  PS --> PDB
  PUS --> PUDB
  NS --> NDB
  GW -. service discovery .-> E[Eureka Server]
  US -. register .-> E
  PS -. register .-> E
  PUS -. register .-> E
  NS -. register .-> E
  GW -. traces .-> Z[Zipkin]
  US -. traces .-> Z
  PS -. traces .-> Z
  PUS -. traces .-> Z
  NS -. traces .-> Z
```

Public Gateway routes are `/api/v1/auth/**` and `/api/v1/users/**` to User Service, `/api/v1/parcels/**` (including both public pickup operations) to Parcel Service, and `/api/v1/notifications/**` to Notification Service. These explicit routes use `lb://` service IDs. Eureka's automatic route locator is disabled, so Pickup Service and internal `/internal/**` endpoints are never exposed through the Gateway. All four business services and the Gateway register with the standalone Eureka Server. Normal client access uses the Gateway; direct service ports remain available for local debugging. Parcel-to-Pickup continues to use the existing `PICKUP_SERVICE_URL` configuration.

## Service responsibilities

### User Service

- Owns accounts, active state, password hashes, and exactly one role per account.
- Authenticates by `universityId` and password and issues signed JWT access tokens.
- JWT claims include `sub` (user UUID), singular `role`, `iss`, `aud`, `iat`, and `exp`. The signing algorithm is HS256. A strong random secret is supplied through environment configuration, is excluded from source control, and is rotated by replacing the configured secret under a planned operational procedure. Token expiry is one hour by default for the initial design; it is configurable.

### Parcel Service

- Owns parcel, status history, collection, registration idempotency, and notification outbox data.
- Validates User Service HS256 JWTs with the shared issuer, audience, and signing secret. It trusts the JWT subject/role for the actor and stores `studentId` only as an opaque UUID reference; it does not connect to the User database.
- Registration creates a parcel in `RECEIVED` and an initial history entry. It does not notify the student.
- Receptionist explicitly invokes the ready action. In one local transaction Parcel Service changes `RECEIVED` to `AWAITING_PICKUP`, appends status history, and records a notification outbox event. Only this transition triggers a `PARCEL_READY` notification.
- Enforces student ownership on every student parcel read and applies staff role checks.
- Exposes both public pickup endpoints, and coordinates with Pickup Service internally for OTP issuance and verification.
- Completes collection by changing `AWAITING_PICKUP` to `COLLECTED` and inserting status history and one collection record in a local transaction.

Parcel Service implements registration, retrieval, owner/staff lists and history, the ready transition, and the public OTP/verification endpoints. It calls Pickup Service internally for OTP issue and atomic verification; only after successful verification does it write `COLLECTED`, history, and one collection record locally. The status model has no direct public `COLLECTED` update.

### Pickup Service

- Owns OTP lifecycle and verification operation audit. It is not exposed through public Gateway routes.
- Generates cryptographically random six-digit values. It stores an HMAC-SHA256 digest using a server-side secret, never plaintext; for safe same-key retry of a timed-out issuance response, it retains a short-lived AES-GCM encrypted response copy under a separate key, deleted at expiry/replacement. Neither OTP plaintext nor digest is returned to reception staff or logged. Plaintext is returned internally to Parcel Service and in the student-facing response only.
- Enforces five-minute expiry, at most five failed attempts, and a 30-second resend cooldown. Issuing a replacement invalidates the prior active OTP.
- Atomically verifies and redeems an OTP once. PostgreSQL advisory locks serialize issue operations by parcel/key; row locks serialize code verification; a unique operation key and keyed request fingerprint make retries safe without persisting submitted codes.
- Exposes internal `/internal/v1/otp/issue` and `/internal/v1/otp/verify` routes only. Calls use the shared environment-provided `X-ParcelPath-Service-Token`; there is no public Pickup API or Gateway route.

### Notification Service

- Owns durable in-app notification records and student list/read operations.
- Accepts idempotent ready-notification requests keyed by outbox event ID. External email and SMS are out of scope.

### Infrastructure

- **Eureka Server:** standalone registry at port 8761. It does not register itself or fetch a registry.
- **API Gateway:** routes the four approved public path groups using Eureka service IDs. It forwards requests without parsing JWTs or duplicating authorization; each business service continues to validate JWT signature, issuer, audience, role, and resource ownership. The login rate limit remains deferred until an approved threshold exists.
- **Zipkin:** official `openzipkin/zipkin:3.5.1` image on port 9411, using its default in-memory store for local development. Applications export Micrometer Tracing spans through Brave. Passwords, JWTs, OTPs, service tokens, hashes, request bodies, and sensitive personal data must not enter logs or spans.
- **PostgreSQL:** one local container with four databases and distinct service credentials. Its named data volume is `parcelpath_postgres_data` and is mounted at `/var/lib/postgresql/data`.

### Local container topology

Docker Compose uses the explicit project name `parcelpath`. PostgreSQL, Zipkin, Eureka, the four business services, Gateway, and the Nginx-served frontend share the Compose network. Application-to-application URLs use Docker DNS (`postgres`, `eureka-server`, `zipkin`, `pickup-service`, and `notification-service`). The frontend proxies `/api/` to Gateway; browser requests do not contain backend service URLs. Gateway, frontend, PostgreSQL, Eureka, and Zipkin are bound to host loopback for local access. Business-service ports are not published, and Gateway continues to define the only public API routes.

Each Java application is built separately through the shared multi-stage Java 21 Dockerfile. The frontend uses a Node 22 build stage and an Nginx runtime stage. Compose health checks gate startup on PostgreSQL, Eureka, and application health; Zipkin remains optional so tracing collector availability cannot gate business requests. The local Maven/Vite process workflow remains supported through the existing localhost defaults and Compose host-port bindings.

All four business services and Gateway use Boot's Brave/Zipkin tracing starter and explicitly set `management.tracing.propagation.type=W3C`, so inbound extraction and outbound injection use the same W3C `traceparent` format. Parcel's Pickup and Notification `RestClient`s use Spring Boot's observation-aware builder; hand-built clients would bypass propagation. The outbox dispatcher runs outside the `/ready` request, so each event-delivery attempt creates its own trace and the Notification Service request is a child span of that delivery trace. No schema change is required. Console logs use structured Logstash JSON and include the Micrometer `traceId` and `spanId` MDC fields. Zipkin export is asynchronous with bounded connection/read timeouts; the reporter is best effort and does not participate in business transactions.

Service names, Zipkin endpoint, sampling probability, and structured log format are environment-configurable. Defaults are `user-service`, `parcel-service`, `pickup-service`, `notification-service`, `api-gateway`, `http://localhost:9411/api/v2/spans`, `1.0`, and `logstash`. Service names must continue to match the Eureka IDs referenced by Gateway routes.

## First-Admin bootstrap

The User Service startup runner uses environment-provided credentials only when `BOOTSTRAP_ADMIN_ENABLED=true` (default `false`). It locks the singleton `admin_bootstrap_state` row in `parcelpath_users` with a PostgreSQL pessimistic row lock. In that transaction, an existing Admin marks bootstrap complete; otherwise, if enabled, the service creates one through the normal validated `UserService` path (including BCrypt) and records its UUID and completion time. The account insert and completion marker commit or roll back together. A completed marker is durable and startup never resets or recreates the account when bootstrap environment values later change. Bootstrap credentials are not logged, returned by APIs, or stored as configuration state in the database. Remove the bootstrap password from the runtime environment after successful provisioning.

## User Service implementation status

User Service implements account persistence and Admin APIs, universityId/password authentication, BCrypt hashing, HS256 JWT issue/validation, stateless authorization, Flyway migrations, and UTC handling. It reads database/JWT settings from environment configuration and validates the schema against Flyway. Eureka registration is deferred to infrastructure work.

## Parcel Service implementation status

Parcel Service runs independently on port 8082 with its own `parcelpath_parcels` database credentials and Flyway migrations V1–V2. It validates shared HS256 tokens, scopes student reads and OTP requests to the JWT subject, stores intake/history/outbox/collection rows transactionally, serializes duplicate idempotency keys in PostgreSQL, and uses JPA optimistic locking for ready/collection transitions. A scheduled dispatcher claims outbox rows with PostgreSQL `FOR UPDATE SKIP LOCKED`, calls Notification Service over REST outside the claim transaction, and marks delivery on success. It does not verify that an opaque `studentId` exists in User Service; that cross-service validation contract remains deferred.

Notification Service runs on port 8084 against its exclusively owned `parcelpath_notifications` database and Flyway V1. It accepts shared-token-protected internal parcel-ready events, deduplicates atomically by event ID, and exposes Student-only list/unread/read operations scoped by the JWT subject. Notifications are in-app only.

Pickup Service runs independently on port 8083 with its own `parcelpath_pickups` credentials and Flyway V1. It stores HMAC digests and short-lived AES-GCM encrypted issuance responses, verifies using a five-attempt lockout, five-minute expiry, and 30-second cooldown, and uses PostgreSQL locks for atomic issue/redemption. It registers with Eureka but retains the configured direct URL for Parcel-to-Pickup REST; internal operations still require the shared random service token.

## Communication flows

1. **Authentication:** client posts `{universityId,password}` through Gateway to User Service. User Service verifies a password hash and returns an HS256 JWT. Validators check signature, issuer, audience, role, and expiry.
2. **Intake:** receptionist submits parcel details and a student UUID to Parcel Service. Parcel Service creates `RECEIVED` and initial status history. No ready notification is sent yet.
3. **Ready and notification:** receptionist calls the ready endpoint. Parcel Service commits the transition to `AWAITING_PICKUP`, history entry, and outbox event together. A lightweight scheduled dispatcher sends the event to Notification Service via REST. Notification Service deduplicates by event ID; it retries at most five times with bounded backoff. Exhausted events remain in the Parcel outbox for inspection/recovery.
4. **OTP issuance:** student requests an OTP through Parcel Service. Parcel Service verifies parcel ownership and `AWAITING_PICKUP`, then calls Pickup Service over a 2-second-connect/5-second-read bounded REST client. Pickup returns the code internally to Parcel Service, which includes it only in the Student response. A repeated same-key request returns the same issuance result while that OTP is active; a fresh key during the cooldown returns `429` and `Retry-After`.
5. **Counter collection:** receptionist submits OTP and `Idempotency-Key` to Parcel Service. Parcel Service checks state, requests atomic verification from Pickup Service using the same operation ID, then commits `COLLECTED`, history, and collection record in a local transaction.

## Transactions, idempotency, and failure handling

There is no distributed ACID transaction across service databases. The ready transition and outbox intent are atomic in Parcel Service; notification persistence is atomic in Notification Service; OTP generation or redemption is atomic in Pickup Service; and collection status/history/record are atomic in Parcel Service.

Admin bootstrap is a separate local User Service transaction: the locked bootstrap-state row, new Admin row, and completion reference share `parcelpath_users`, so PostgreSQL commits them atomically. This does not create a cross-service transaction.

Idempotency keys are scoped by service, operation/route, and authenticated actor. A key is bound to a keyed HMAC fingerprint of the canonical request, so a database dump cannot be used to brute-force a six-digit OTP from the fingerprint. Same key and same request returns the original status/body; same key with a different request returns `409 Conflict`. Unique constraints and transactional insert-or-read behavior handle concurrent duplicates safely. Intake keys are retained for 24 hours after completion. OTP issuance keys and encrypted response copies are retained until the OTP expires (at most five minutes), while OTP audit rows follow the project's audit retention. Pickup verification operation records are retained with OTP audit data so a post-failure retry can resolve the original result.

If an OTP issuance response times out, the student retries with the same key and same request to receive the same code/expiry; a new key within the 30-second cooldown returns `429` and `Retry-After`. A replacement request invalidates the previous code only when the new issuance commits. If OTP redemption succeeds but Parcel Service fails to commit collection, retrying the same verification key returns the prior verification success and Parcel Service completes the local transition. Different keys cannot redeem that OTP. If automatic retry cannot recover, staff may issue a replacement only after confirming no collection exists. No cross-service atomicity is claimed.

## Concurrent pickup protection

- Pickup Service checks OTP status, expiry, and attempt count and changes `ACTIVE` to `REDEEMED` atomically. A conditional update/row lock plus unique operation record permits one redemption. Same-key duplicates resolve to one recorded result; different keys cannot reuse the code.
- Parcel Service uses JPA `@Version` and requires current state `AWAITING_PICKUP`. It writes the transition, exactly one collection row, and one collection history entry in one transaction. A unique constraint on `collections.parcel_id` is a final guard.
- Two distinct concurrent attempts may both reach verification races, but only one operation can redeem the OTP and only one parcel transition can commit. Losers receive `409 Conflict` (or invalid/replayed OTP response according to recorded state); no duplicate collection/history rows are written.

## Load-test scenarios

**A. Normal load test:** send 100 concurrent requests mixed across parcel listing, parcel details, and notification reads. Record request mix, throughput, latency percentiles, and HTTP errors with the environment and data volume. No latency threshold or performance result is asserted in Phase 0.

**B. Concurrency correctness test:** launch multiple simultaneous pickup attempts against the same eligible parcel/OTP. Assert exactly one successful collection, exactly one collection record, and exactly one `COLLECTED` status-history entry. Include repeated same-key and different-key attempts.

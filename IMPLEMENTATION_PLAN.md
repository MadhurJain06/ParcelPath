# ParcelPath Implementation Plan

Phase 0 has been approved. Implementation proceeds service by service; status below tracks the completed User, Parcel, Pickup, and Notification work.

## Phase 0 — Requirements and architecture (finalized for review)

Deliver and approve the seven source-of-truth documents. **Complete.**

## Phase 1 — Project baseline and configuration

- Pin compatible Java 21 / Spring Boot 4.1.3 / Spring Cloud 2025.1.5 / Maven baseline. **Complete and verified.**
- Define repository structure, profiles, common error envelope, service credentials, JWT issuer/audience, one-hour default expiry, HS256 secret provisioning/rotation, OTP HMAC/encryption secrets, clock/UUID conventions, timeouts, and trace propagation.
- Ensure secrets are environment supplied and excluded from Git.
- User Service baseline and environment configuration are established. Shared cross-service tracing and service credential conventions remain for later phases.

## Phase 2 — Local infrastructure and service skeletons

- Create one PostgreSQL container initialized with four databases and distinct service users/credentials.
- Add separate Eureka, API Gateway, and Zipkin applications/containers plus Docker Compose.
- Create business service skeletons with health endpoints, discovery, tracing, OpenAPI, and separate migrations.
- PostgreSQL Compose and four databases already exist; User, Parcel, Pickup, and Notification services have Flyway migrations. Eureka/Gateway/Zipkin remain unimplemented.
- Dependency: Phase 1 version/config decisions.

## Phase 3 — User Service and authentication

- Implement one-role user persistence, universityId/password authentication, adaptive password hashing, HS256 issue/validation, and Admin account/role APIs.
- Add tests for login, claims, expiry, role checks, and secret/configuration failures.
- User Service APIs/authentication/persistence, one-time Admin bootstrap, and unit/PostgreSQL integration tests are implemented. Bootstrap uses Flyway V2, a PostgreSQL-locked singleton state row, normal account validation and BCrypt, and an atomic account-plus-marker transaction. It is environment-configured and disabled by default.
- Eureka registration is deferred to infrastructure work.

## Phase 4 — Parcel Service core and ready/outbox flow

- Implement registration as `RECEIVED`, explicit `/ready` transition, status history, outbox event, student ownership filters, staff search, and optimistic locking.
- Notification Service API, event deduplication, Flyway schema, Student authorization and Parcel outbox dispatcher are implemented. Delivery is capped at five attempts; exhausted events require manual operational recovery.
- Core Parcel Service endpoints, schema, JWT authorization, status history, outbox persistence/dispatch, registration idempotency, and PostgreSQL concurrency tests are implemented. Pickup/collection is implemented in Phase 5; identity lookup remains unimplemented.
- Dependency: Phase 3 identity and roles.

## Phase 5 — Pickup Service and public Parcel orchestration

- Implemented six-digit generation, HMAC digest, encrypted short-lived issuance replay copy, five-minute expiry, five failed attempts, 30-second cooldown, replacement invalidation, atomic single-use verification, audit, and idempotency semantics.
- Implemented Parcel Service public OTP routes and internal REST coordination; collection commits status/history/unique collection record with `@Version`.
- Automated tests cover expiry, wrong-code lockout, replacement/cooldown, replay, concurrent verification, database migration, and service-token rejection. Network timeout/partial-commit fault injection remains for end-to-end hardening.
- Dependency: Phase 1 contracts and Phase 4 parcel state model; can overlap with Notification work.

## Phase 6 — Gateway and end-to-end workflow

- Route auth/users to User Service, all public parcel and pickup paths to Parcel Service, notifications to Notification Service; do not expose `/pickup/**` publicly.
- Add JWT edge validation, service-level authorization, trace propagation, rate limiting, and service credentials.
- Exercise intake → ready → notification → OTP → collection and outage/retry paths.
- Dependency: Phases 3–5.

## Phase 7 — Verification, hardening, and demonstrations

- Review migrations, access isolation, secrets, logs, retries/timeouts, health checks, OpenAPI, and trace coverage.
- Run automated unit/integration/security tests.
- Normal load: 100 concurrent mixed parcel list/detail/notification-read requests; record throughput, latency percentiles, HTTP errors, profile, dataset, and environment.
- Concurrency correctness: concurrent pickup attempts on one parcel; assert one success, one collection row, and one collection history entry.
- Report measured values only; do not set an unsupported latency guarantee.
- Dependency: end-to-end workflow.

## Dependency overview

```mermaid
flowchart TD
  P0[Phase 0 approved] --> P1[Versions and security/config contracts]
  P1 --> P2[Infrastructure and service skeletons]
  P2 --> P3[User Service and auth]
  P3 --> P4[Parcel core, ready transition, outbox]
  P1 --> P4N[Notification Service]
  P4 --> P5[Pickup orchestration and collection]
  P3 --> P5
  P4N --> P6[Gateway and end-to-end flow]
  P5 --> P6
  P6 --> P7[Tests, hardening, and two load scenarios]
```

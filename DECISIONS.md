# ParcelPath Decisions and Phase 0 Approval

The following architectural and product decisions were explicitly approved in the Phase 0 finalization request. The approved stack versions are pinned below.

## Approved decisions

| ID | Approved decision | Consequence / alternative |
| --- | --- | --- |
| D-01 | Four business services: User, Parcel, Pickup, Notification; separate Eureka, API Gateway, and Zipkin infrastructure applications/containers. | Keeps ownership boundaries while matching project scope. Modular monolith was considered but does not meet the microservices learning objective. |
| D-02 | Java 21, Spring Boot 4.1.3, Spring Cloud 2025.1.5, Maven, PostgreSQL, Spring Data JPA, Spring Security/JWT, REST, Netflix Eureka, Spring Cloud Gateway, JUnit 5/Mockito, Springdoc OpenAPI, Micrometer Tracing/Zipkin, Docker Compose. | Spring Cloud 2025.1.5 supports Boot 4.1.x. |
| D-03 | Each account has exactly one role: `ADMIN`, `RECEPTIONIST`, or `STUDENT`; login is `universityId` plus password. | No multi-role join table or email login in the initial design. |
| D-04 | JWT uses HS256. Claims include `sub`, singular `role`, issuer, audience, issued-at, and expiry. Strong random signing secret comes from environment configuration and is never committed to Git. | Shared-secret validation is simple for the project; asymmetric signatures are deferred. One-hour expiry is the initial default. |
| D-05 | OTP is six digits, expires in five minutes, allows at most five failed attempts, and has a 30-second resend cooldown. | Cryptographic randomness; HMAC-SHA256 digest with environment-provided secret; plaintext never stored/logged. Replacement invalidates prior active code. |
| D-06 | One local PostgreSQL container hosts four separate databases: `parcelpath_users`, `parcelpath_parcels`, `parcelpath_pickups`, `parcelpath_notifications`. Each service has separate credentials and sole ownership; cross-service references are UUIDs. | Separate containers are not required for local development. No cross-database joins/FKs. |
| D-07 | Notifications are in-app only. | No external email/SMS provider in initial release. |
| D-08 | Normal parcel lifecycle is exactly `RECEIVED -> AWAITING_PICKUP -> COLLECTED`. Registration creates `RECEIVED`; Receptionist explicitly marks ready; ready transition creates notification outbox intent; successful verification enables collection; no transition out of collected. | Removes automatic ready-on-registration. |
| D-09 | Public pickup endpoints remain under Parcel Service: `/api/v1/parcels/{parcelId}/pickup-otp` and `/pickup-verifications`. Parcel Service coordinates internally with Pickup Service. | Gateway routes `/api/v1/parcels/**` to Parcel Service. No public `/pickup/**` route. |
| D-10 | Parcel Service owns parcel state/history/collection and notification outbox; Pickup Service owns OTP and verification records; Notification Service owns in-app notifications; User Service owns accounts. | No distributed transaction across service databases. |
| D-11 | Use a Parcel Service transactional outbox and bounded REST retry for ready notifications; Notification Service deduplicates by event ID. | Durable dispatch without a broker; Kafka is not included. |
| D-12 | Protect collection with atomic OTP redemption, stable idempotency key, Parcel JPA `@Version`, state precondition, and unique collection-per-parcel constraint. | Prevents duplicate collection while supporting retry after partial failure. No distributed ACID transaction is claimed. |
| D-13 | Idempotency keys are scoped by operation/route and actor, bound to canonical request fingerprint; same key/same request returns original result, different request conflicts; concurrent duplicates resolve to one result. | Intake keys retained 24 hours; OTP issuance response cache only through OTP expiry; verification records retained with OTP audit. |
| D-14 | Docker Compose/local deployment; no Kafka, Redis, Kubernetes, or unnecessary infrastructure. | Add infrastructure only if measured need and approved scope justify it. |
| D-15 | Two load demonstrations: 100 concurrent mixed read requests; and simultaneous pickup attempts against one parcel asserting one successful collection, one collection row, one collected-history entry. | Measure and report throughput, latency percentiles, and errors for normal load. No invented results or latency guarantee. |
| D-16 | First Admin is provisioned by an opt-in, one-time User Service startup bootstrap using environment credentials; any pre-existing Admin satisfies bootstrap. | A singleton row in `parcelpath_users` is locked and completed in the same transaction as normal Admin creation. Bootstrap is disabled by default, is not a public API, and never resets/recreates an Admin after completion. |
| D-17 | Parcel Service stores student identifiers as opaque UUID references in this phase; actor identity always comes from the validated JWT. | No User Service REST lookup or cross-database FK is used. Valid student UUID provisioning remains an upstream responsibility until the service-to-service identity contract is selected. |
| D-18 | Parcel registration uses a dedicated environment-provided HMAC-SHA256 key for idempotency fingerprints and database-sequence tracking codes. | The idempotency key is not reused from JWT signing material. Tracking codes use `PP-{UTC year}-{six-digit sequence}`; concurrent duplicate requests serialize on the scoped database unique key and locked response row. |
| D-19 | Parcel API accepts optional staff filters (`studentId`, `status`, exact `trackingCode`), offers `/parcels/my` as a student list alias, and caps page size at 100. | Optional intake text limits are 200/200/1,000 characters for carrier/reference/description; ready reason is limited to 1,000. These are implementation-level API bounds. |
| D-20 | Until service identity is implemented with Eureka/Gateway, Parcel-to-Pickup REST uses a shared random environment token in `X-ParcelPath-Service-Token`; comparison is constant-time and the token is separate from JWT, OTP HMAC, idempotency HMAC, and encryption keys. | Minimal for the local university project and keeps internal operations private. Do not expose the Pickup port through Gateway. Require TLS or replace with mTLS/service identity before deployment outside trusted local development. |
| D-21 | Pickup issue operations use PostgreSQL transaction advisory locks by parcel/key; OTP verification uses a PostgreSQL row-level lock, plus unique constraints on one active OTP and operation keys. | Serializes simultaneous requests without Redis or a broker. Parcel still owns collection, `@Version`, collection row, and status history. |
| D-22 | Pickup and Parcel continue their approved responsibilities even when the task is labelled Phase 3: the approved implementation plan names Pickup Service as Phase 5 after Parcel core (Phase 4). | Keep the existing source-of-truth plan numbering; no phase renumbering was requested. |
| D-23 | Parcel-to-Pickup HTTP calls use a 2-second connect timeout and 5-second read timeout; recovery uses the existing stable idempotency keys rather than unbounded automatic retries. | Bounds request/resource occupancy and preserves the documented retry behavior without a circuit breaker dependency. |

## Security and retry details

- Ready-event delivery uses a scheduled Parcel dispatcher and the existing shared `X-ParcelPath-Service-Token`. It claims rows with `FOR UPDATE SKIP LOCKED`, calls Notification Service with 2-second connect/5-second read timeouts, and allows five attempts with exponential delay capped at 30 seconds. Exhausted rows remain undelivered with a sanitized error and are not retried automatically. Notification's unique `source_event_id` handles duplicate or ambiguous delivery responses. Manual replay tooling is deferred.

- HS256 secret, OTP HMAC secret, and OTP response-encryption key are separate strong random environment-supplied secrets, excluded from source control and logs. Basic local development may use an untracked environment file; deployment secret injection/rotation procedure must be defined before deployment.
- Token default expiry is one hour. Validators require expected issuer and audience as well as valid signature and expiry.
- OTP issuance supports an idempotency key. Because a timed-out response must be reproducible without persisting plaintext, Pickup Service may keep an authenticated-encrypted response copy until the five-minute expiry; the HMAC digest remains the verification value. Same-key retry returns the same code/expiry. A new key inside cooldown receives `429 Retry-After`; replacement invalidates old code only when replacement succeeds.
- Verification idempotency key is the operation ID across Parcel and Pickup Services. Pickup persists verified outcome before Parcel's local collection commit. If that commit fails, same-key retry returns prior verification success and Parcel retries its status/history/collection transaction. A different key cannot redeem the OTP. Manual reissue is a recovery path only after staff checks no collection exists.
- Generic idempotency scope is `(operation/route, actor, key)` plus a keyed HMAC request fingerprint. Concurrent same-key requests insert-or-read one result. Same key with different body is `409`. The keyed HMAC avoids offline guessing of six-digit codes from database records. Intake result records remain 24 hours; issuance response copy lasts only until OTP expiry; verification operation rows persist with OTP audit records. Audit retention duration still needs university policy confirmation.

## Cross-service transaction boundary

No distributed ACID transaction spans databases. Parcel ready transition and outbox row commit locally; notification record commits locally; OTP issue/redemption commits locally in Pickup; parcel collection state/history/record commit locally in Parcel. REST retries and idempotency handle partial failures. The approach is intentionally simpler than saga orchestration or a broker and exposes the recovery behavior clearly.

## Remaining implementation details (not Phase 0 blockers)

- Spring Boot 4.1.3 and Spring Cloud 2025.1.5 are pinned and official compatibility guidance confirms the pair. Review future service dependency selections against the same BOM.
- Flyway is selected for User Service; Parcel and Pickup follow the same migration approach. Select a load-test tool, local secret injection method, and production service-to-service identity mechanism in later phases.
- Set data/audit retention with university privacy policy; verification record retention follows that policy.
- Confirm whether email is mandatory user profile data and how student/staff UUIDs are provisioned/validated. `universityId` is the login identifier; cross-service identity validation contract must be chosen before coding.
- Define the operational JWT and OTP secret rotation procedure, beyond the rule that secrets are external and never committed.

## User Service implementation decisions and status

- **Implemented:** account APIs, universityId/password login, BCrypt, HS256 JWT issue/validation using Spring Security Nimbus support, Flyway migration, stateless authorization, UTC timestamps, and PostgreSQL-backed integration tests.
- **Migration:** `V1__create_users.sql` creates `users` with unique universityId/email and a database check for the single permitted role. Hibernate validates the schema rather than auto-updating it.
- **Password hashing:** BCrypt work factor defaults to 12 and is configurable within a bounded range. BCrypt accepts at most 72 UTF-8 bytes; longer values are rejected rather than truncated. No additional minimum password-length rule was introduced.
- **Token validation:** HS256 secret must decode from Base64 to at least 32 bytes. Validators check issuer, audience, expiry, signature, and role claim. Default token life is one hour.
- **Configuration:** `.env.example` is safe to commit; `.env` and variants are ignored. Compose initialization reads role passwords from container environment. Existing PostgreSQL data directories are not recreated; initialization runs only on a fresh volume.
- **First Admin bootstrap:** opt-in via `BOOTSTRAP_ADMIN_ENABLED` (default false) and the `BOOTSTRAP_ADMIN_*` environment variables. Flyway V2 seeds a durable singleton marker. PostgreSQL row locking serializes startup instances; Admin creation uses existing validation and BCrypt, and creation plus marker completion commit atomically. Any pre-existing Admin completes the marker. Once complete, startup ignores later bootstrap credential changes. Remove bootstrap credentials after first successful startup. No credentials are logged or exposed through an API.
- **Test database:** PostgreSQL integration tests use a disposable Testcontainers database and do not connect to or migrate the existing local databases.
- **Deferred:** Eureka registration, other microservices, tracing, and OpenAPI generation.

## Remaining behavior questions

- **Deactivation and existing JWTs:** Deactivation blocks future login, but previously issued stateless JWTs remain valid until their one-hour expiry. Immediate revocation would require a policy/mechanism not specified in the approved design.
- **Existing local DB credentials:** Initialization scripts run only on a fresh data directory. For existing databases, `.env` values must match current DB role passwords or the roles must be explicitly rotated without deleting data.
- **Login throttling:** The API contract calls login rate limited, but no threshold is approved and no limiter is currently active in User Service. Apply it at Gateway after selecting a limit.

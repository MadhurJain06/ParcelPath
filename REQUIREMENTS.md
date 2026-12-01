# ParcelPath Requirements

## Scope and actors

ParcelPath handles campus parcel intake through collection for one university deployment. Initial notifications are in-app only. Courier integration, payment, multiple campuses, email/SMS, Kafka, Redis, Kubernetes, and external operations systems are out of scope.

Approved stack baseline: Java 21, Spring Boot 4.1.3, Spring Cloud 2025.1.5, Maven, PostgreSQL, Spring Data JPA, Spring Security/JWT, REST, Eureka, Spring Cloud Gateway, JUnit 5, and Mockito. Spring Cloud 2025.1.5 supports Boot 4.1.x.

Each account has exactly one role: `ADMIN`, `RECEPTIONIST`, or `STUDENT`. Login identifier is `universityId`. Admin manages accounts and roles; Receptionist registers and prepares parcels and completes counter handover; Student views only their own parcels and notifications and requests pickup OTPs.

## Functional requirements

| ID | Requirement | Priority |
| --- | --- | --- |
| FR-01 | Authenticate using universityId and password; issue a signed, expiring HS256 JWT with sub, singular role, issuer, audience, issued-at, and expiry claims. | Must |
| FR-02 | Admin can create/deactivate users and assign exactly one of the three roles. | Must |
| FR-03 | Receptionist registers a parcel associated with an existing student; it is created in `RECEIVED`. | Must |
| FR-04 | Receptionist explicitly marks a `RECEIVED` parcel ready, transitioning it to `AWAITING_PICKUP`. | Must |
| FR-05 | Only the ready transition creates a durable notification dispatch intent; registration alone sends no notification. | Must |
| FR-06 | Parcel status follows exactly `RECEIVED -> AWAITING_PICKUP -> COLLECTED`; no transition out of `COLLECTED` is allowed. | Must |
| FR-07 | Parcel Service records each status change with timestamp, actor, and source/reason. | Must |
| FR-08 | Student parcel and notification reads are scoped to the authenticated JWT subject; request parameters cannot select another user. | Must |
| FR-09 | Student may request an OTP only for an owned parcel in `AWAITING_PICKUP`. | Must |
| FR-10 | Generate cryptographically random six-digit OTPs; store an HMAC-SHA256 digest using a server-side secret; never log/store plaintext. A short-lived encrypted response copy is allowed only to support same-key retry. | Must |
| FR-11 | OTP expires after five minutes, allows at most five failed attempts, enforces 30-second resend cooldown, and replacement invalidates previous active OTP. | Must |
| FR-12 | Only the student receives the OTP in the issuance response. Receptionist-facing responses never expose code or digest. | Must |
| FR-13 | Parcel Service exposes public OTP request and verification routes and coordinates with internal Pickup Service. | Must |
| FR-14 | Successful OTP verification permits a single transition to `COLLECTED`, with exactly one collection record and one collection history entry. | Must |
| FR-15 | Notification Service stores idempotent in-app ready notifications; students can list and mark their own notifications read. | Must |
| FR-16 | APIs return consistent validation/authentication/authorization/conflict/rate-limit errors and trace IDs. | Must |
| FR-17 | Provide OpenAPI descriptions for service APIs. | Should |

## Security, reliability, and quality requirements

| ID | Requirement | Initial acceptance intent |
| --- | --- | --- |
| NFR-01 | Authorization | Services enforce roles and ownership; Gateway authentication does not replace service authorization. |
| NFR-02 | JWT security | HS256 strong random secret comes from environment configuration, is never committed to Git, and is not logged. Tokens include issuer/audience/expiry and have a one-hour default expiry. |
| NFR-03 | OTP security | HMAC-SHA256 digest uses a server-side secret; secrets are external configuration; comparison and active-to-redeemed transition are atomic. |
| NFR-04 | Concurrency | Parcel updates use JPA `@Version`; state precondition and unique constraints prevent duplicate collection; OTP can be redeemed only once. |
| NFR-05 | Auditability | Preserve parcel history, collection, and OTP verification outcomes without plaintext OTP. |
| NFR-06 | Data ownership | Four business services own isolated databases and credentials; no cross-service table access, join, or foreign key. Cross-service references use UUIDs. |
| NFR-07 | Resilience | Ready-event outbox is durable and retried; Pickup REST connect/read timeouts are bounded at 2/5 seconds; same-key retry can recover a partial pickup operation. |
| NFR-08 | Observability | Micrometer trace context flows through Gateway and REST calls to Zipkin; secrets are excluded from logs/spans. |
| NFR-09 | Automated verification | Plan JUnit 5/Mockito unit tests plus persistence, security, integration, and concurrency correctness checks. |
| NFR-10 | Load demonstration | Run normal-load and concurrency-correctness scenarios at 100 concurrent requests/attempts and record measured outcomes. No performance SLA is promised. |
| NFR-11 | Simplicity | Use REST, PostgreSQL, Eureka, Gateway, Zipkin, and Docker Compose only; no Kafka, Redis, or Kubernetes at this stage. |

## Idempotency behavior

Keys are scoped by operation/route and actor, bound to a canonical request fingerprint, and protected by unique constraints. Same key plus same request returns the original result; same key plus different request returns `409 Conflict`. Concurrent duplicate submissions use insert-or-read semantics and return the single committed result. Intake keys are retained for 24 hours; OTP issuance key/ciphertext records last only through OTP expiry; verification operation records follow OTP audit retention. Notification source event IDs are unique. OTP issuance retries with the same key return the same code and expiry via a short-lived encrypted response copy; a new key within cooldown returns `429` and `Retry-After`.

## Error behavior

- `401 Unauthorized`: token missing, invalid, or expired.
- `403 Forbidden`: role or ownership denied.
- `404 Not Found`: missing or intentionally concealed resource.
- `409 Conflict`: stale version, invalid transition, already collected, or idempotency key reused with a different request.
- `422 Unprocessable Entity`: well-formed but incorrect/expired/replayed OTP (documented response code distinguishes the reason without exposing secrets).
- `429 Too Many Requests`: OTP resend cooldown, failed-attempt lockout, or configured login rate limit; include `Retry-After` when meaningful.

## State invariants

- Exactly three parcel statuses: `RECEIVED`, `AWAITING_PICKUP`, `COLLECTED`.
- Only valid normal transitions are `RECEIVED -> AWAITING_PICKUP -> COLLECTED`.
- Registration produces `RECEIVED`; explicit ready action produces `AWAITING_PICKUP` and notification intent.
- At most one collection row and one transition history entry to `COLLECTED` per parcel.
- Each user has exactly one role; student identity comes from validated token subject.
- OTP: six digits, five-minute expiry, five failed attempts maximum, 30-second resend cooldown, single-use.

## User Service implementation status

Implemented requirements include User Service APIs/authentication, the one-time Admin bootstrap, the core Parcel Service routes, and Pickup/collection requirements FR-09–FR-14. Parcel Service enforces JWT role/ownership, but `studentId` is opaque and is not checked against User Service in this phase; FR-03's existing-student validation remains incomplete pending the identity contract. Notification delivery, outbox dispatch, and immediate revocation of existing JWTs remain later work or policy decisions. Eureka, Gateway, tracing, and 100-request load demonstrations also remain future work.

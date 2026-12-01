# ParcelPath Database Design

## Deployment and ownership

The approved stack baseline is Java 21, Spring Boot 4.1.3, and Spring Cloud 2025.1.5. Local Docker Compose uses one PostgreSQL container hosting four separate databases: `parcelpath_users`, `parcelpath_parcels`, `parcelpath_pickups`, and `parcelpath_notifications`. Each service has a distinct database user/credential and migration set, and can access only its own database. Eureka, Gateway, and Zipkin are separate applications/containers. Cross-service references are UUIDs without foreign keys. Timestamps use UTC `timestamptz`. User Service runs Flyway migrations and Hibernate schema validation (`ddl-auto=validate`), not automatic schema updates.

## User Service — `parcelpath_users`

### `users`

`id UUID PK`; `university_id VARCHAR UNIQUE NOT NULL`; `email VARCHAR UNIQUE NOT NULL`; `display_name VARCHAR NOT NULL`; `password_hash VARCHAR NOT NULL`; `role VARCHAR NOT NULL CHECK IN ('ADMIN','RECEPTIONIST','STUDENT')`; `active BOOLEAN NOT NULL`; `created_at`, `updated_at TIMESTAMPTZ NOT NULL`.

Exactly one role is stored on each user row; there is no `user_roles` join table. `university_id` is the login identifier. Passwords use BCrypt with a configurable work factor (default 12); values above BCrypt's 72 UTF-8-byte input limit are rejected rather than silently truncated. Email is required and unique under the approved schema/API. The initial migration is `V1__create_users.sql` under User Service resources. A database check permits only `ADMIN`, `RECEPTIONIST`, and `STUDENT`.

### `admin_bootstrap_state` — User Service

`id SMALLINT PK CHECK (id = 1)`; `completed_at TIMESTAMPTZ nullable`; `admin_user_id UUID nullable FK -> users.id`. Flyway `V2__add_admin_bootstrap_state.sql` creates and seeds exactly one pending row. A check constraint requires the completion timestamp and Admin reference to be both null or both populated. User Service takes a PostgreSQL `PESSIMISTIC_WRITE` lock on this row before deciding whether to bootstrap. The service transaction creates the Admin through the normal `UserService` path and updates this row atomically. Any existing `ADMIN` account permanently satisfies bootstrap, irrespective of configured bootstrap university ID; after completion, changed environment values are ignored. Bootstrap credentials are not persisted in this table.

## Parcel Service — `parcelpath_parcels`

### `parcels`

| Attribute | Type / rule | Notes |
| --- | --- | --- |
| id | UUID, PK | Internal resource ID |
| tracking_code | VARCHAR(32), unique, not null | `PP-{UTC year}-{six-digit sequence}` from a PostgreSQL sequence |
| student_id | UUID, not null, indexed | User Service UUID, no cross-database FK |
| carrier | TEXT, nullable | Request validation limit: 200 characters |
| carrier_reference | TEXT, nullable | Request validation limit: 200 characters |
| description | TEXT, nullable | Request validation limit: 1,000 characters |
| status | VARCHAR/enum, not null | `RECEIVED`, `AWAITING_PICKUP`, `COLLECTED` |
| received_at | TIMESTAMPTZ, not null | Intake time |
| ready_at | TIMESTAMPTZ, nullable | Set when receptionist marks ready |
| version | BIGINT, not null | JPA `@Version` |
| created_by | UUID, not null | Receptionist/admin identity |
| created_at / updated_at | TIMESTAMPTZ, not null | Audit timestamps |

### `parcel_status_history`

`id UUID PK`; `parcel_id UUID FK -> parcels.id`; `from_status` nullable only for creation; `to_status`; `changed_by UUID`; `changed_at TIMESTAMPTZ`; `source` (`INTAKE`, `READY`, `PICKUP`); `reason` nullable. Append-only through service API; index `(parcel_id, changed_at)`. Registration inserts one `RECEIVED` history entry, ready action inserts one `AWAITING_PICKUP`, and successful collection inserts one `COLLECTED` entry.

Student UUIDs are opaque references with no foreign key to `parcelpath_users`; Parcel Service does not call User Service to verify them in this phase. `created_by` and `changed_by` are always taken from the validated JWT subject.

### `collections`

`id UUID PK`; `parcel_id UUID FK UNIQUE -> parcels.id`; `student_id UUID`; `verified_by UUID`; `collected_at TIMESTAMPTZ`; `pickup_operation_id UUID UNIQUE`. The unique parcel constraint prevents more than one collection record. Parcel Flyway V2 creates this table with the Pickup workflow.

The table is created by `V2__add_parcel_collections.sql` with the Pickup/collection implementation.

### `notification_outbox`

`id UUID PK`; `event_type` (`PARCEL_READY`); `aggregate_id` parcel UUID; `payload JSONB` containing parcel/student UUIDs and tracking code; `created_at`; `attempt_count`; `next_attempt_at`; `delivered_at` nullable; `last_error` sanitized/bounded nullable. A parcel-ready transition inserts the outbox row in the same transaction. Index pending rows for dispatch. The event ID is Notification Service's deduplication key. Parcel dispatch makes up to five attempts with exponential delays capped at 30 seconds. Exhausted rows remain undelivered and excluded from automatic dispatch; the existing schema is unchanged.

### `request_idempotency`

`id UUID PK`; `operation_scope`; `actor_id UUID`; `idempotency_key`; `request_fingerprint CHAR(64)` (HMAC-SHA256); nullable `response_status` and `response_body JSONB` while an operation is in progress; `created_at`; `expires_at`. Unique `(operation_scope, actor_id, idempotency_key)`. Intake entries expire 24 hours after completion. A separate environment-provided Parcel idempotency key is used; JWT signing material is not reused. PostgreSQL `INSERT ... ON CONFLICT DO NOTHING` plus a row lock serializes duplicates, and the original response is stored in the same transaction as parcel changes. Expired rows are removed opportunistically on subsequent idempotent operations. Request bodies are not stored.

## Pickup Service — `parcelpath_pickups`

### `pickup_otps`

`id UUID PK`; `parcel_id UUID`; `student_id UUID`; `otp_digest BYTEA NOT NULL`; `response_ciphertext BYTEA nullable`; `idempotency_key VARCHAR(128) NOT NULL`; `request_fingerprint CHAR(64) NOT NULL`; `created_at`; `expires_at` (creation + five minutes); `failed_attempts INT NOT NULL DEFAULT 0`; `status` (`ACTIVE`, `REDEEMED`, `EXPIRED`, `LOCKED`, `REPLACED`); `redeemed_at nullable`; `redeemed_by UUID nullable`; `version BIGINT`. Unique `(student_id, idempotency_key)` scopes issuance retry keys; a partial unique index permits at most one `ACTIVE` OTP per parcel.

`otp_digest` is HMAC-SHA256 over the six-digit code with a server-side secret. `response_ciphertext` is an AES-GCM copy used only to reproduce the original issuance response on same-key timeout retry; a 12-byte nonce is stored with the ciphertext. It uses a separate environment-supplied encryption key and is cleared when replaced/redeemed or by scheduled cleanup within 60 seconds of expiry. Plaintext is never persisted or logged. PostgreSQL advisory locks serialize issuance per parcel and active row locks serialize verification. Lookup index: `(parcel_id, student_id, status)`.

### `verification_operations`

`id UUID PK`; `operation_scope`; `requested_by UUID`; `idempotency_key`; `request_fingerprint` (keyed HMAC of canonical request); `otp_id UUID nullable`; `parcel_id UUID`; `outcome`; `result_code`; `created_at`; `completed_at`. Unique `(operation_scope, requested_by, idempotency_key)`. Persist without submitted OTP. Same key/same fingerprint returns stored outcome; different fingerprint conflicts. A keyed HMAC prevents offline OTP guessing from a database dump. Keep for at least the OTP audit retention period so partial collection retry can resolve a redeemed code. Retention duration is not set yet.

## Notification Service — `parcelpath_notifications`

### `notifications`

`id UUID PK`; `recipient_student_id UUID`; `type` (`PARCEL_READY`); `title`; `message`; `parcel_id UUID` conceptual reference only; `created_at`; `read_at nullable`; `source_event_id UUID UNIQUE`. Index `(recipient_student_id, created_at DESC)` and a partial unread index. Unique source event makes outbox delivery retries idempotent. A nullable `read_at` is the read status.

## Relationships and transaction boundaries

```mermaid
erDiagram
  USERS ||--o{ PARCELS : student_uuid_reference
  PARCELS ||--o{ PARCEL_STATUS_HISTORY : records
  PARCELS ||--o| COLLECTIONS : collected_once
  PARCELS ||--o{ PICKUP_OTPS : parcel_uuid_reference
  PICKUP_OTPS ||--o{ VERIFICATION_OPERATIONS : verified_by
  USERS ||--o{ NOTIFICATIONS : recipient_uuid_reference
```

Only relationships among tables within the same named service database are physical foreign keys: Parcel owns its history/collections/outbox/idempotency; Pickup owns OTP and verification rows; Notification owns notification rows. Edges across databases describe UUID references only.

## Integrity and concurrency

- Unique constraints cover tracking code, one collection per parcel, notification source event, and scoped idempotency keys.
- Parcel Service commits state, status history, and collection row together, guarded by `@Version` and `status = AWAITING_PICKUP`.
- Pickup Service atomically checks expiry and attempt count and redeems only an `ACTIVE` OTP. Concurrent request keys serialize through unique operation creation and conditional update.
- Pickup migration is `V1__create_pickup_schema.sql`; Parcel migration V2 adds collections. Each service migrates only its own database.
- These guarantees are local to each database. No database transaction crosses service boundaries; see [ARCHITECTURE.md](ARCHITECTURE.md).

User Service credentials are environment supplied. The Docker initialization script reads DB-role passwords from the container environment and runs only when PostgreSQL initializes a new data directory. Updating the script does not change passwords in an existing database volume.

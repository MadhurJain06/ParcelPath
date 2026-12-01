# ParcelPath API Design

## Conventions and routing

Approved stack baseline: Java 21, Spring Boot 4.1.3, and Spring Cloud 2025.1.5. Public base path is `/api/v1`; normal client calls use Gateway at port 8080 (direct service ports remain available for local debugging). Gateway routes `/api/v1/auth/**` and `/api/v1/users/**` to User Service, `/api/v1/parcels/**` (including both public pickup operations) to Parcel Service, and `/api/v1/notifications/**` to Notification Service. Explicit routes use Eureka service IDs; discovery-generated routes are disabled. There is no public `/pickup/**` route or route for `/internal/**`. Parcel Service calls Pickup Service internally over REST.

Protected calls use `Authorization: Bearer <JWT>`. JWT claims are `sub` (UUID), singular `role`, `iss`, `aud`, `iat`, `exp`; signing is HS256. The Gateway forwards the token without validating or transforming it; owning services remain responsible for JWT validation, role checks, and resource ownership. JSON uses camelCase; list endpoints are paginated. Errors include timestamp, status, code, message, and traceId.

Micrometer Tracing consumes and produces W3C `traceparent` context across HTTP requests. The Gateway forwards the active context to routed services; Parcel's HTTP clients propagate it to Pickup. Parcel's asynchronous outbox delivery begins a separate delivery trace and propagates it to Notification Service. Tracing headers do not change request or response bodies or authorization rules. Logs and spans must exclude credentials, JWT values, OTPs, and request bodies.

For idempotent operations, `Idempotency-Key` is scoped by operation and actor and bound to a keyed HMAC fingerprint of the canonical request (including an OTP if present), avoiding offline guessing from a database dump. Same key/same request returns original status and body; same key/different request returns `409`. Concurrent same-key requests resolve to one committed result. Intake keys live 24 hours after completion; OTP issuance keys and encrypted retry response last no longer than the five-minute OTP; verification operation rows follow OTP audit retention. Notification deduplicates on outbox event ID.

## Public endpoint list

| Method and path | Owning service | Authorization | Purpose |
| --- | --- | --- | --- |
| `POST /api/v1/auth/login` | User | Public, rate limited | Login with universityId/password; issue JWT |
| `POST /api/v1/users` | User | Admin | Create user with exactly one role |
| `GET /api/v1/users/{userId}` | User | Admin or self | Read safe profile fields |
| `PATCH /api/v1/users/{userId}/active` | User | Admin | Activate/deactivate account |
| `PUT /api/v1/users/{userId}/role` | User | Admin | Set the user's single role |
| `POST /api/v1/parcels` | Parcel | Receptionist, Admin | Register parcel in `RECEIVED`; no notification yet |
| `PATCH /api/v1/parcels/{parcelId}/ready` | Parcel | Receptionist, Admin | Transition `RECEIVED` to `AWAITING_PICKUP`; enqueue notification |
| `GET /api/v1/parcels` | Parcel | Student (own only); staff search | Paginated parcel list |
| `GET /api/v1/parcels/my` | Parcel | Student | Paginated alias for the authenticated student's own parcel list |
| `GET /api/v1/parcels/{parcelId}` | Parcel | Student (owner); Receptionist/Admin | Parcel details |
| `GET /api/v1/parcels/{parcelId}/history` | Parcel | Student (owner); Receptionist/Admin | Paginated status history |
| `POST /api/v1/parcels/{parcelId}/pickup-otp` | Parcel (coordinates Pickup) | Student (owner) | Issue six-digit OTP; plaintext returned only to student |
| `POST /api/v1/parcels/{parcelId}/pickup-verifications` | Parcel (coordinates Pickup) | Receptionist, Admin | Verify OTP and complete collection |
| `GET /api/v1/notifications` | Notification | Student (own only) | List own in-app notifications |
| `GET /api/v1/notifications/unread` | Notification | Student (own only) | List own unread in-app notifications |
| `PATCH /api/v1/notifications/{notificationId}/read` | Notification | Student (owner) | Mark own notification read |

Internal service operations, including OTP create/verify and ready-event delivery, use service credentials; they are not public Gateway endpoints.

Current Pickup Service internal routes are `POST /internal/v1/otp/issue` and `POST /internal/v1/otp/verify` on port 8083. Notification Service accepts `POST /internal/v1/events/parcel-ready` for Parcel's outbox dispatcher. Internal routes require `X-ParcelPath-Service-Token`, configured identically in the calling and receiving service environments. These routes are not part of the client API and must not be added to Gateway routing.

## Example requests and responses

### Login

`POST /api/v1/auth/login`

```json
{"universityId":"s123456","password":"example-secret"}
```

`200 OK`

```json
{"accessToken":"<signed-jwt>","tokenType":"Bearer","expiresIn":3600,"user":{"id":"be9d2e6e-815e-4a01-82b9-68289ed746dd","displayName":"A. Student","role":"STUDENT"}}
```

### Register parcel (initial status only)

`POST /api/v1/parcels`, Receptionist/Admin JWT, required `Idempotency-Key` (1–128 characters).

```json
{"studentId":"be9d2e6e-815e-4a01-82b9-68289ed746dd","carrier":"Campus Post","carrierReference":"CP-88310","description":"Small parcel"}
```

`studentId` is a required UUID. `carrier` and `carrierReference` are optional strings up to 200 characters; `description` is optional up to 1,000 characters. Parcel Service stores `studentId` as an opaque UUID reference without a User Service lookup or cross-database foreign key in this phase. Optional text is trimmed; blank values are stored as null.

`201 Created`

```json
{"id":"0a86e129-a2fa-4f1f-9eb4-af124317c3ef","trackingCode":"PP-2026-000042","studentId":"be9d2e6e-815e-4a01-82b9-68289ed746dd","status":"RECEIVED","receivedAt":"2026-12-01T10:30:00Z","readyAt":null,"version":0}
```

### Mark ready

`PATCH /api/v1/parcels/0a86e129-a2fa-4f1f-9eb4-af124317c3ef/ready`, Receptionist/Admin JWT. The request can be empty; it may include an optional reason up to 1,000 characters. An optional `Idempotency-Key` replays the original response for a same-key/same-request retry.

`200 OK`

```json
{"id":"0a86e129-a2fa-4f1f-9eb4-af124317c3ef","status":"AWAITING_PICKUP","readyAt":"2026-12-01T10:35:00Z","version":1}
```

This transaction appends status history and creates the outbox event. A repeated transition is a `409` unless the same idempotency key is replayed.

### Student list

`GET /api/v1/parcels?page=0&size=20` with Student JWT. `GET /api/v1/parcels/my` is an alias. Page defaults are 0 and 20; size is limited to 1–100. Staff may filter with `studentId`, `status`, or exact `trackingCode`. Student results always use JWT `sub`; specifying `studentId` as a student is rejected.

```json
{"items":[{"id":"0a86e129-a2fa-4f1f-9eb4-af124317c3ef","trackingCode":"PP-2026-000042","status":"AWAITING_PICKUP","receivedAt":"2026-12-01T10:30:00Z"}],"page":0,"size":20,"totalItems":1}
```

Status history accepts the same `page` and `size` parameters (defaults 0 and 20, maximum size 100) and returns `{ "items": [...], "page": 0, "size": 20, "totalItems": 2 }` in change-time order.

### Request OTP

`POST /api/v1/parcels/0a86e129-a2fa-4f1f-9eb4-af124317c3ef/pickup-otp` as the owning Student, with an issuance `Idempotency-Key`.

`201 Created`

```json
{"otp":"483921","expiresAt":"2026-12-01T10:40:00Z","parcelId":"0a86e129-a2fa-4f1f-9eb4-af124317c3ef"}
```

Expiry is five minutes from issue. The response is student-only; staff responses never contain OTP or digest. Same key and same request while that issuance remains active returns the same response. A new key inside the 30-second cooldown gets `429` with `Retry-After`; after cooldown a new issuance replaces the active code and clears its encrypted response copy. New issue keys are unique per student and are not reusable after expiration/replacement.

### Verify and collect

`POST /api/v1/parcels/0a86e129-a2fa-4f1f-9eb4-af124317c3ef/pickup-verifications` as Receptionist/Admin with a stable `Idempotency-Key`.

```json
{"otp":"483921"}
```

`200 OK`

```json
{"parcelId":"0a86e129-a2fa-4f1f-9eb4-af124317c3ef","status":"COLLECTED","collectedAt":"2026-12-01T10:36:00Z","verifiedBy":"a13f9cac-1aa2-4f35-a715-fac75a04c048","version":2}
```

Same key/same request returns the original result; same key/different OTP returns `409`. Concurrent same-key requests return one result. A different key cannot replay a redeemed OTP. If Pickup commits redemption and Parcel Service fails, retry with the same key lets Parcel Service finish its local collection transaction.

## Internal Pickup operations (service-to-service only)

`POST /internal/v1/otp/issue`, header `X-ParcelPath-Service-Token` and `Idempotency-Key`, accepts `{"parcelId":"<uuid>","studentId":"<uuid>"}` and returns the same code/expiry shape as the public Student response. This plaintext response is consumed only by Parcel Service and is never returned to staff.

`POST /internal/v1/otp/verify`, header `X-ParcelPath-Service-Token`, accepts `{"parcelId":"<uuid>","requestedBy":"<staff-user-uuid>","otp":"123456","idempotencyKey":"<key>"}`. It returns `{"verified":true,"resultCode":"OTP_VERIFIED","operationId":"<uuid>"}` on success; unsuccessful checks return `verified:false` and a result code. The submitted OTP is never persisted; the keyed fingerprint is.

### Notifications

`GET /api/v1/notifications?page=0&size=20` returns only the JWT subject's notifications:

```json
{"items":[{"id":"0fdc4a54-891d-4ad9-96b5-8f814e902219","type":"PARCEL_READY","title":"Parcel ready for pickup","message":"A parcel is ready at reception.","parcelId":"0a86e129-a2fa-4f1f-9eb4-af124317c3ef","createdAt":"2026-12-01T10:35:01Z","readAt":null}],"page":0,"size":20,"totalItems":1}
```

`PATCH /api/v1/notifications/{notificationId}/read` returns `200 OK` with `{ "id": "...", "readAt": "..." }`; repeated updates are idempotent.

`GET /api/v1/notifications/unread?page=0&size=20` has the same response shape and returns only unread records belonging to the authenticated Student. Notification routes require a Student JWT; a notification that is absent or belongs to another student returns `404`.

Parcel Service delivers ready events to `POST /internal/v1/events/parcel-ready`, protected by `X-ParcelPath-Service-Token`. Body: `{"eventId":"<outbox-uuid>","parcelId":"<parcel-uuid>","studentId":"<student-uuid>","trackingCode":"PP-2026-000001"}`. Successful and duplicate deliveries return `204 No Content`; invalid credentials return `401`. This internal route is not a client API or public Gateway route.

## Errors

Use `400` for malformed input, `401` for invalid/expired authentication, `403` for role/ownership denial, `404` for absent/hidden resources, `409` for state/version/idempotency conflicts, `422` for incorrect/expired/replayed OTP, and `429` for cooldown/attempt/rate limits. OTP outcomes must be specific enough for client behavior without exposing code/hash. All errors include trace ID and omit internal stack traces/secrets.

## User Service implementation status

Implemented routes: login, Admin user creation, self/Admin profile lookup, Admin activation/deactivation, and Admin singular-role assignment. Responses contain safe account fields and never include password hashes. Remaining endpoints in the public endpoint table belong to later service phases and are not implemented yet.

The endpoint table marks login as rate limited, but no login rate limiter is active in User Service. Apply the limit at Gateway when that service is implemented, after an approved threshold is selected.

Parcel Service core routes are implemented through ready, history, OTP issue, verification, and collection. The student list alias `/api/v1/parcels/my`, exact staff search filters (`studentId`, `status`, `trackingCode`), page size maximum 100, and field limits are implementation additions recorded in DECISIONS.md. `studentId` is accepted as an opaque UUID in this phase; User Service does not validate the referenced student.

Notification Service implements Student list, unread, and mark-read APIs, plus its token-protected internal event endpoint. The Parcel dispatcher allows five attempts with exponential delay capped at 30 seconds; exhausted outbox records remain available for inspection.

# ParcelPath

ParcelPath is a university campus parcel management system for registering deliveries, notifying students, issuing pickup OTPs, and recording counter collection. Phase 0 is approved. User, Parcel, Pickup, and Notification Services are implemented with independent databases and migrations. Eureka provides discovery, API Gateway provides explicit public routes, and Micrometer Tracing exports sampled traces to Zipkin.

## Objectives

- Give reception staff an auditable way to register, prepare, and hand over parcels.
- Let students view only parcels and notifications associated with their own account and request a short-lived pickup OTP.
- Demonstrate manageable REST microservices with service discovery, centralized routing, independent data ownership, and distributed tracing.
- Provide a basis for automated tests and two reproducible 100-concurrent-request demonstrations.

## React frontend

The Phase 7 React frontend is in [`frontend/`](frontend/README.md). It uses React 19, Vite, Tailwind CSS, shadcn-style UI primitives, React Router, Axios, Zustand, and Lucide. The Receptionist workspace supports parcel search, registration, detail/history, ready transitions, and collection verification. Start backend services and API Gateway first, then run `npm install` and `npm run dev` from `frontend/`. The browser client uses `http://localhost:8080` by default; configure `VITE_API_BASE_URL` in `frontend/.env.local` to change it. The Gateway allows the exact development origin `http://localhost:5173`, methods `GET, POST, PUT, PATCH, DELETE, OPTIONS`, and headers `Authorization, Content-Type, Idempotency-Key`; credentials are disabled. Restart Gateway after changing its CORS settings.

## Roles and lifecycle

Each account has exactly one role: `ADMIN`, `RECEPTIONIST`, or `STUDENT`. Login uses `universityId` and password. The normal parcel lifecycle is exactly:

`RECEIVED -> AWAITING_PICKUP -> COLLECTED`

Receptionist registration creates `RECEIVED`. A receptionist explicitly marks the parcel ready; this changes it to `AWAITING_PICKUP` and creates a durable notification dispatch intent. Successful OTP verification permits collection. No transition out of `COLLECTED` is allowed in the initial release.

## Finalized architecture

Four business services own separate databases: User, Parcel, Pickup, and Notification. A single local PostgreSQL container hosts the four isolated databases `parcelpath_users`, `parcelpath_parcels`, `parcelpath_pickups`, and `parcelpath_notifications`; services use separate credentials and never access another service's tables. Eureka and API Gateway are infrastructure applications; Zipkin runs as the official `openzipkin/zipkin` Docker image. Public pickup endpoints are routed to Parcel Service, which coordinates with Pickup Service internally over REST. Notifications are in-app only.

Notification Service stores in-app parcel-ready notices. Parcel Service's transactional outbox delivers events through a shared-token-protected internal endpoint. Delivery is at-least-once, Notification deduplicates by event ID, and Parcel makes at most five attempts. Students can list, filter to unread, and mark their own notifications read.

The Gateway is the public entry point at port 8080. It routes auth/users to User Service, parcels (including public pickup operations) to Parcel Service, and notifications to Notification Service. Pickup Service and all `/internal/**` endpoints have no Gateway route. The Gateway forwards JWTs unchanged; business services continue to enforce authentication and authorization. Micrometer Tracing with Brave propagates W3C trace context through Gateway and observation-aware Parcel Service `RestClient` calls. Outbox delivery runs asynchronously, so each dispatch attempt starts a delivery trace that continues into Notification Service rather than reusing the original `/ready` request span. Trace and span IDs are included in structured logs; tokens, passwords, OTPs, and service secrets are not logged.

### Run the containerized stack

The root Compose project builds the six Java applications from the shared multi-stage `services/Dockerfile`, builds the frontend with Node 22, and serves it through Nginx. Copy `.env.example` to `.env` if needed and preserve the existing database passwords and secret values. Compose overrides host-only service URLs with Docker DNS; the root `.env` is not copied into any image. The frontend uses same-origin `/api` requests, which Nginx forwards only to API Gateway.

```powershell
docker compose config --quiet
docker compose up --build -d --wait
docker compose ps
```

Open the frontend at `http://localhost:5173`, Gateway at `http://localhost:8080`, Eureka at `http://localhost:8761`, and Zipkin at `http://localhost:9411/zipkin`. PostgreSQL, Eureka, Zipkin, Gateway, and frontend host bindings are restricted to loopback; business-service ports are not published. Compose explicitly uses project `parcelpath` and volume `parcelpath_postgres_data`, mounted at `/var/lib/postgresql/data`. The database initialization script only runs against an empty data directory. Do not use `docker compose down -v`, remove the volume, or change its name. To stop the stack while retaining the database, use `docker compose stop`.

The existing host-based workflow remains available. To use Maven/Vite processes instead of their containers while retaining PostgreSQL, Zipkin, and Eureka in Compose, run `docker compose stop frontend api-gateway user-service parcel-service pickup-service notification-service`; then follow the local startup steps below. Host-run services continue using the `localhost` URLs from `.env` and `application.properties`.

### Start discovery and Gateway locally

Set `EUREKA_DEFAULT_ZONE=http://localhost:8761/eureka/` and `ZIPKIN_ENDPOINT=http://localhost:9411/api/v2/spans` in root `.env` (these defaults are suitable when Java services run directly on the host). Start PostgreSQL and Zipkin with `docker compose up -d postgres zipkin`. Start Eureka with `mvn spring-boot:run` from `services/eureka-server`; start each business service from its own directory, then start `mvn spring-boot:run` from `services/api-gateway`. Eureka UI is at `http://localhost:8761`, Zipkin UI at `http://localhost:9411/zipkin`, and API requests use `http://localhost:8080`. The four service ports (8081–8084) remain available for direct debugging. Java services are launched via Maven.

### Start locally

1. Copy `.env.example` to `.env`, set all database passwords to match the existing PostgreSQL volume, and set `PARCELPATH_INTERNAL_SERVICE_TOKEN` to a random value of at least 32 characters. Set `NOTIFICATION_DB_USERNAME=notification_service` and `NOTIFICATION_DB_URL=jdbc:postgresql://localhost:5432/parcelpath_notifications`. Use the JWT secret, issuer, and audience already configured for User Service. `EUREKA_DEFAULT_ZONE` defaults to `http://localhost:8761/eureka/` for host-launched Java services.
2. Start PostgreSQL and Zipkin with `docker compose up -d postgres zipkin` from the project root. Zipkin stores traces in memory for local development; stopping/recreating the container clears them.
3. In separate terminals, run `mvn spring-boot:run` from `services/eureka-server`, then from each of `services/user-service`, `services/parcel-service`, `services/pickup-service`, `services/notification-service`, and `services/api-gateway`. These services load the root `.env`. Eureka is available at 8761, Zipkin at 9411, Gateway at 8080, and direct service ports 8081–8084 remain available for debugging. Flyway applies service migrations; existing databases and migrations are preserved.
4. In Postman, use Gateway URLs for client calls: log in at `POST http://localhost:8080/api/v1/auth/login` and keep the Student token. With a Receptionist/Admin token, register a parcel and call `PATCH http://localhost:8080/api/v1/parcels/{parcelId}/ready`; Parcel writes the outbox event and its dispatcher delivers it automatically. Then call `GET http://localhost:8080/api/v1/notifications` or `/api/v1/notifications/unread` with the Student token. Mark a notification read with `PATCH http://localhost:8080/api/v1/notifications/{notificationId}/read`. Direct service ports are available to compare/debug the same public APIs.

## Approved technology choices

Java 21, Spring Boot 4.1.3, Spring Cloud 2025.1.5, Maven, PostgreSQL, Spring Data JPA, Spring Security with JWT, REST, Netflix Eureka, Spring Cloud Gateway, JUnit 5, Mockito, Springdoc OpenAPI, Micrometer Tracing with Zipkin, and Docker Compose. Spring Cloud 2025.1.5 supports Boot 4.1.x. No Kafka, Redis, Kubernetes, or external email/SMS is in scope.

Tracing configuration uses `USER_SERVICE_NAME`, `PARCEL_SERVICE_NAME`, `PICKUP_SERVICE_NAME`, `NOTIFICATION_SERVICE_NAME`, and `API_GATEWAY_SERVICE_NAME` for service identities, `TRACING_SAMPLING_PROBABILITY` for sampling, `ZIPKIN_ENDPOINT` for the reporter, and `STRUCTURED_LOG_FORMAT` for JSON console logs. Keep service names aligned with Gateway route IDs unless those routes are updated too. Sampling defaults to `1.0` for local demonstrations; lower it for busier deployments. Missing Zipkin does not gate business request handling; asynchronous span export may be dropped while the collector is unavailable.

## Security and concurrency

JWTs use HS256 with claims `sub`, singular `role`, `iss`, `aud`, `iat`, and `exp`. A strong random signing secret comes from environment configuration, is never committed to Git, and is shared only with token validators. OTPs are cryptographically random six-digit values, expire after five minutes, allow at most five failed attempts, and have a 30-second resend cooldown. Verification is atomic and single-use. Parcel updates use JPA `@Version`, state preconditions, and a unique collection-per-parcel constraint to prevent duplicate handovers.

## Load demonstrations

1. Normal load: 100 concurrent requests mixing parcel lists, parcel details, and notification reads; record throughput, latency percentiles, and HTTP errors.
2. Concurrency correctness: simultaneous pickup attempts for the same parcel; assert exactly one successful collection, one collection record, and one collection status-history entry.

No performance result or latency guarantee is claimed before measurement. See [ARCHITECTURE.md](ARCHITECTURE.md), [REQUIREMENTS.md](REQUIREMENTS.md), [DATABASE_DESIGN.md](DATABASE_DESIGN.md), [API_DESIGN.md](API_DESIGN.md), [IMPLEMENTATION_PLAN.md](IMPLEMENTATION_PLAN.md), and [DECISIONS.md](DECISIONS.md).

## Phase status

Phase 0 is approved. User Service core and its one-time Admin bootstrap, Parcel Service core and outbox delivery, Pickup Service/collection workflow, Notification Service, Eureka, API Gateway, and Zipkin tracing configuration are implemented. End-to-end tracing in the local Docker environment must be verified with all services running.

## User Service local setup

1. Copy `.env.example` to `.env`, open it, and replace placeholders. Generate `JWT_SECRET_BASE64` using `openssl rand -base64 32` or another cryptographically secure generator. Never commit `.env`.
2. For a fresh local database volume, start PostgreSQL. The initialization script creates all four databases and service users. On an already initialized volume, the script does not run again: use current DB role passwords in `.env` or rotate the roles in place. Do not remove the existing volume.
3. Start from the User Service module so it can import the repository `.env`:

```powershell
Copy-Item .env.example .env
notepad .env
docker compose up -d postgres
Set-Location services/user-service
& 'C:\Program Files\Apache\Maven\apache-maven-3.9.16\bin\mvn.cmd' spring-boot:run
```

If Maven is on PATH, `mvn spring-boot:run` can replace the absolute Maven path. Flyway applies migrations and Hibernate validates the schema. Application, JVM, Hibernate, and database connection time zones use UTC.

### One-time first-Admin setup

After verifying the first login, stop User Service, remove or blank the bootstrap values, keep `BOOTSTRAP_ADMIN_ENABLED=false`, and restart. This clears the credentials held by the running startup component as well as the local configuration source.

Bootstrap is disabled by default. For the first startup against a User Service database with no Admin, provide `BOOTSTRAP_ADMIN_ENABLED=true` and unique values for `BOOTSTRAP_ADMIN_UNIVERSITY_ID`, `BOOTSTRAP_ADMIN_EMAIL`, `BOOTSTRAP_ADMIN_DISPLAY_NAME`, and `BOOTSTRAP_ADMIN_PASSWORD` through a secret manager or the ignored local `.env` file. The bootstrap password must satisfy existing user validation and BCrypt's 72 UTF-8-byte maximum. Start User Service once; its startup transaction creates the account and records completion. Verify the Admin can sign in, then immediately remove the password and other bootstrap values and set `BOOTSTRAP_ADMIN_ENABLED=false`. An existing Admin permanently satisfies bootstrap, regardless of configured university ID. Once the database marker is complete, changed bootstrap environment values will not reset or recreate an Admin. Never paste bootstrap values into logs, terminal transcripts, or source control.

For local `.env` setup, edit the five `BOOTSTRAP_ADMIN_*` entries before starting User Service. When provisioning has succeeded, blank/remove those values and keep `BOOTSTRAP_ADMIN_ENABLED=false`. Do not delete or reset `admin_bootstrap_state` to repeat bootstrap; use the authenticated Admin account APIs for account management.

Environment variables are listed in `.env.example`: `POSTGRES_*` configures the local container; `USER_DB_URL`, `USER_DB_USERNAME`, and `USER_DB_PASSWORD` configure the User Service connection; `JWT_SECRET_BASE64`, `JWT_ISSUER`, `JWT_AUDIENCE`, and `JWT_TTL` configure tokens; `PASSWORD_BCRYPT_STRENGTH` configures password hashing; and `BOOTSTRAP_ADMIN_ENABLED` plus `BOOTSTRAP_ADMIN_*` configure optional first-Admin provisioning. The four service DB passwords are passed to the PostgreSQL initialization script on first initialization. User Service does not read the other three services' DB credentials.

## Parcel Service local setup

The PostgreSQL initialization script creates `parcelpath_parcels` owned by `parcel_service`. Ensure `.env` contains the correct `PARCEL_DB_URL`, `PARCEL_DB_USERNAME`, and `PARCEL_DB_PASSWORD` values, plus the same `JWT_SECRET_BASE64`, `JWT_ISSUER`, and `JWT_AUDIENCE` as User Service. Generate `PARCEL_IDEMPOTENCY_HMAC_SECRET_BASE64` separately with `openssl rand -base64 32`; never reuse the JWT secret. From the repository root:

```powershell
docker compose up -d postgres
Set-Location services/parcel-service
& 'C:\Program Files\Apache\Maven\apache-maven-3.9.16\bin\mvn.cmd' spring-boot:run
```

Parcel Service listens on port 8082. Flyway applies its migration and Hibernate validates it. `PARCEL_DB_URL` defaults to `jdbc:postgresql://localhost:5432/parcelpath_parcels`; `PARCEL_DB_USERNAME` defaults to `parcel_service`. Registration idempotency is scoped by actor and operation; its request fingerprint and original response are kept for 24 hours. User IDs are stored as opaque UUID references until a cross-service identity lookup contract is approved.

## Pickup workflow local setup

Pickup Service owns `parcelpath_pickups` and listens on port 8083. It exposes only internal routes; public OTP routes remain in Parcel Service. Set these unique secrets in ignored `.env` using independent values from `openssl rand -base64 32`: `PICKUP_OTP_HMAC_SECRET_BASE64`, `PICKUP_OTP_ENCRYPTION_KEY_BASE64`, and `PICKUP_IDEMPOTENCY_HMAC_SECRET_BASE64`. Also set `PARCELPATH_INTERNAL_SERVICE_TOKEN` to a separate random value of at least 32 characters. Parcel Service uses the same internal token and `PICKUP_SERVICE_URL=http://localhost:8083`. Set `PICKUP_DB_URL`, `PICKUP_DB_USERNAME`, and `PICKUP_DB_PASSWORD` to the Pickup database connection values. Never log or commit these values.

Start Pickup Service and Parcel Service in separate terminals, from the repository root:

```powershell
Set-Location services/pickup-service
& 'C:\Program Files\Apache\Maven\apache-maven-3.9.16\bin\mvn.cmd' spring-boot:run
```

In another terminal:

```powershell
Set-Location services/parcel-service
& 'C:\Program Files\Apache\Maven\apache-maven-3.9.16\bin\mvn.cmd' spring-boot:run
```

The pickup flow requires both services and PostgreSQL to be running. Flyway applies Pickup V1 and Parcel V2; do not reset or recreate the existing PostgreSQL volume.

In Postman, authenticate using User Service and use the returned JWT:

1. As Receptionist/Admin, register a parcel with `POST http://localhost:8082/api/v1/parcels` and mark it ready with `PATCH http://localhost:8082/api/v1/parcels/{parcelId}/ready`.
2. As that parcel's Student, send `POST http://localhost:8082/api/v1/parcels/{parcelId}/pickup-otp` with `Authorization: Bearer <student-token>` and a unique `Idempotency-Key`. The student response contains the six-digit code.
3. At the counter, send `POST http://localhost:8082/api/v1/parcels/{parcelId}/pickup-verifications` with `Authorization: Bearer <staff-token>`, a stable `Idempotency-Key`, and JSON `{"otp":"123456"}`. A valid code returns `COLLECTED`.

Do not call Pickup Service directly from Postman. It requires the private `X-ParcelPath-Service-Token` header and is not a public client API.

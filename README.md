# ParcelPath

ParcelPath is a university campus parcel management system for registering deliveries, notifying students, issuing pickup OTPs, and recording counter collection. Phase 0 is approved. The User Service has been implemented with database migrations, authentication, account administration APIs, and automated tests. Other business microservices and Eureka/Gateway/Zipkin applications have not been implemented.

## Objectives

- Give reception staff an auditable way to register, prepare, and hand over parcels.
- Let students view only parcels and notifications associated with their own account and request a short-lived pickup OTP.
- Demonstrate manageable REST microservices with service discovery, centralized routing, independent data ownership, and distributed tracing.
- Provide a basis for automated tests and two reproducible 100-concurrent-request demonstrations.

## Roles and lifecycle

Each account has exactly one role: `ADMIN`, `RECEPTIONIST`, or `STUDENT`. Login uses `universityId` and password. The normal parcel lifecycle is exactly:

`RECEIVED -> AWAITING_PICKUP -> COLLECTED`

Receptionist registration creates `RECEIVED`. A receptionist explicitly marks the parcel ready; this changes it to `AWAITING_PICKUP` and creates a durable notification dispatch intent. Successful OTP verification permits collection. No transition out of `COLLECTED` is allowed in the initial release.

## Finalized architecture

Four business services own separate databases: User, Parcel, Pickup, and Notification. A single local PostgreSQL container hosts the four isolated databases `parcelpath_users`, `parcelpath_parcels`, `parcelpath_pickups`, and `parcelpath_notifications`; services use separate credentials and never access another service's tables. Eureka, API Gateway, and Zipkin remain separate infrastructure applications/containers. Public pickup endpoints are routed to Parcel Service, which coordinates with Pickup Service internally over REST. Notifications are in-app only.

## Approved technology choices

Java 21, Spring Boot 4.1.3, Spring Cloud 2025.1.5, Maven, PostgreSQL, Spring Data JPA, Spring Security with JWT, REST, Netflix Eureka, Spring Cloud Gateway, JUnit 5, Mockito, Springdoc OpenAPI, Micrometer Tracing with Zipkin, and Docker Compose. Spring Cloud 2025.1.5 supports Boot 4.1.x. No Kafka, Redis, Kubernetes, or external email/SMS is in scope.

## Security and concurrency

JWTs use HS256 with claims `sub`, singular `role`, `iss`, `aud`, `iat`, and `exp`. A strong random signing secret comes from environment configuration, is never committed to Git, and is shared only with token validators. OTPs are cryptographically random six-digit values, expire after five minutes, allow at most five failed attempts, and have a 30-second resend cooldown. Verification is atomic and single-use. Parcel updates use JPA `@Version`, state preconditions, and a unique collection-per-parcel constraint to prevent duplicate handovers.

## Load demonstrations

1. Normal load: 100 concurrent requests mixing parcel lists, parcel details, and notification reads; record throughput, latency percentiles, and HTTP errors.
2. Concurrency correctness: simultaneous pickup attempts for the same parcel; assert exactly one successful collection, one collection record, and one collection status-history entry.

No performance result or latency guarantee is claimed before measurement. See [ARCHITECTURE.md](ARCHITECTURE.md), [REQUIREMENTS.md](REQUIREMENTS.md), [DATABASE_DESIGN.md](DATABASE_DESIGN.md), [API_DESIGN.md](API_DESIGN.md), [IMPLEMENTATION_PLAN.md](IMPLEMENTATION_PLAN.md), and [DECISIONS.md](DECISIONS.md).

## Phase status

Phase 0 is approved. User Service core is implemented and verified; its initial Admin bootstrap path is unresolved. Eureka, Gateway, Zipkin, and Parcel/Pickup/Notification Services remain for their later implementation phases.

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

If Maven is on PATH, `mvn spring-boot:run` can replace the absolute Maven path. Flyway applies migrations and Hibernate validates the schema. Application, JVM, Hibernate, and database connection time zones use UTC. No bootstrap-admin mechanism is defined yet; see [DECISIONS.md](DECISIONS.md) before using Admin-only APIs on a fresh database.

Environment variables are listed in `.env.example`: `POSTGRES_*` configures the local container; `USER_DB_URL`, `USER_DB_USERNAME`, and `USER_DB_PASSWORD` configure the User Service connection; `JWT_SECRET_BASE64`, `JWT_ISSUER`, `JWT_AUDIENCE`, and `JWT_TTL` configure tokens; `PASSWORD_BCRYPT_STRENGTH` configures password hashing. The four service DB passwords are passed to the PostgreSQL initialization script on first initialization. User Service does not read the other three services' DB credentials.

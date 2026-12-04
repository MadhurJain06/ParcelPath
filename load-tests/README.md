# ParcelPath k6 load tests

This suite exercises the existing public API through the API Gateway. It does not change service code or data schemas. Every script rejects non-local `BASE_URL` values: use only `http://localhost:8080`, loopback, or `host.docker.internal` for local development. Do not point these tests at production or shared environments.

## Install k6 on Windows

Install using Winget or Chocolatey, then open a new terminal and verify:

```powershell
winget install k6 --source winget
k6 version
```

Chocolatey alternative: `choco install k6`. See the [official Grafana k6 install guide](https://grafana.com/docs/k6/latest/set-up/install-k6/).

## Start ParcelPath locally

From the project root, start PostgreSQL and Zipkin:

```powershell
docker compose up -d postgres zipkin
```

Start Eureka, User, Parcel, Pickup, Notification, and API Gateway in separate terminals using the startup sequence in the root `README.md` (run `mvn spring-boot:run` from each service directory). Wait until Eureka reports the services available and confirm API Gateway responds at `http://localhost:8080`. Use dedicated, non-production test accounts. The student account must be active. No credentials or JWTs are in this repository.

Set credentials in the current PowerShell session. Values are read by k6 from environment variables and are never printed by the scripts:

```powershell
$env:BASE_URL = 'http://localhost:8080'
$env:K6_ADMIN_UNIVERSITY_ID = Read-Host 'Admin test university ID'
$env:K6_ADMIN_PASSWORD = Read-Host 'Admin test password' -AsSecureString | ConvertFrom-SecureString -AsPlainText
$env:K6_RECEPTIONIST_UNIVERSITY_ID = Read-Host 'Receptionist test university ID'
$env:K6_RECEPTIONIST_PASSWORD = Read-Host 'Receptionist test password' -AsSecureString | ConvertFrom-SecureString -AsPlainText
$env:K6_STUDENT_UNIVERSITY_ID = Read-Host 'Student test university ID'
$env:K6_STUDENT_PASSWORD = Read-Host 'Student test password' -AsSecureString | ConvertFrom-SecureString -AsPlainText
```

For the negative login check, provide a known non-existent ID and an intentionally invalid password (not a real user's password):

```powershell
$env:K6_INVALID_UNIVERSITY_ID = '__parcelpath_k6_nonexistent__'
$env:K6_INVALID_PASSWORD = Read-Host 'One-off invalid test password' -AsSecureString | ConvertFrom-SecureString -AsPlainText
```

These commands keep passwords out of command history. Clear the variables when finished with `Remove-Item Env:K6_*` and `Remove-Item Env:BASE_URL`.

Required variables are `BASE_URL`, `K6_ADMIN_UNIVERSITY_ID`, `K6_ADMIN_PASSWORD`, `K6_RECEPTIONIST_UNIVERSITY_ID`, `K6_RECEPTIONIST_PASSWORD`, `K6_STUDENT_UNIVERSITY_ID`, and `K6_STUDENT_PASSWORD`. The authentication scenario also requires `K6_INVALID_UNIVERSITY_ID` and `K6_INVALID_PASSWORD`. Optional controls are `K6_AUTH_ROLE`, `LOAD_PROFILE`, `K6_READ_P95_MS`, `K6_REGISTRATION_ITERATIONS`, `K6_WRITE_VUS`, `K6_LIFECYCLE_ITERATIONS`, `K6_LIFECYCLE_VUS`, and `K6_NOTIFICATION_WAIT_SECONDS`.

## Scenarios

From the project root, change to `load-tests` before running the commands below. Start with the read-only parcel and notification scenarios. Each summary is written to `results/`; result files are ignored by Git.

```powershell
Set-Location .\load-tests
k6 run --summary-export results/parcel-reads-smoke.json .\scenarios\parcel-reads.js
k6 run --summary-export results/notifications-smoke.json .\scenarios\notifications.js
k6 run --summary-export results/authentication-smoke.json .\scenarios\authentication.js
```

`parcel-reads.js` logs in once during setup as Admin, Receptionist, and Student. It calls the Admin and Receptionist parcel lists, Student `/parcels/my`, and detail/history endpoints when a parcel is available. Student details are selected from that student's own list.

`authentication.js` tests one selected role (`K6_AUTH_ROLE`, default `ADMIN`) and also checks rejection of the invalid test credentials. Login limit enforcement is not active in the current backend; this scenario exercises authentication, not a rate-limit threshold.

`notifications.js` reads all and unread Student notifications. The end-to-end delivery assertion is part of `parcel-lifecycle.js`, which marks a newly registered parcel ready and polls the student unread endpoint for that parcel.

### Load profiles

Read scenarios accept `LOAD_PROFILE=smoke|light|medium|target`. Each ramps up, holds, then ramps down. The existing `smoke` profile remains 10 VUs with its original stages. `light` ramps 0→5→15→25 VUs, holds 25, then ramps down (45 seconds total). `medium` ramps 0→10→25→50 VUs, holds 50 for 20 seconds, then ramps down (50 seconds total):

| Profile | Peak virtual users |
| --- | ---: |
| `smoke` (default) | 10 |
| `light` | 25 |
| `medium` | 50 |
| `target` | 100 |

Run these profiles separately; do not start with target load:

```powershell
k6 run -e LOAD_PROFILE=smoke .\scenarios\parcel-reads.js
k6 run -e LOAD_PROFILE=light .\scenarios\parcel-reads.js
k6 run -e LOAD_PROFILE=medium .\scenarios\parcel-reads.js
k6 run -e LOAD_PROFILE=target .\scenarios\parcel-reads.js
```

To run only the requested 25-VU read test and save its summary:

```powershell
k6 run -e LOAD_PROFILE=light --summary-export results/parcel-reads-25vu.json .\scenarios\parcel-reads.js
```

To run the 50-VU read profile from Docker, from the `load-tests` directory after setting the required test-account environment variables:

```powershell
$loadTestsPath = (Get-Location).Path
docker run --rm -i `
  --mount "type=bind,source=$loadTestsPath,target=/work" `
  --workdir /work `
  --env BASE_URL=http://host.docker.internal:8080 `
  --env LOAD_PROFILE=medium `
  --env K6_ADMIN_UNIVERSITY_ID --env K6_ADMIN_PASSWORD `
  --env K6_RECEPTIONIST_UNIVERSITY_ID --env K6_RECEPTIONIST_PASSWORD `
  --env K6_STUDENT_UNIVERSITY_ID --env K6_STUDENT_PASSWORD `
  grafana/k6 run --summary-export=/work/results/parcel-reads-50vu.json /work/scenarios/parcel-reads.js
```

The exported summary is written on the host to `load-tests/results/parcel-reads-50vu.json`.

The read API p95 threshold defaults to 500 ms and can be changed with `K6_READ_P95_MS`. HTTP failure rate must stay below 1%; checks must pass at a rate above 99%. k6 summaries include request rate, average/p90/p95/p99 duration, failed requests, checks, and dropped iterations. `api_errors` breaks HTTP errors down by endpoint and status. Endpoint-specific `name` tags let the summary/output backend group request durations by route.

### Bounded write scenarios

Write scenarios do not use the staged VU profiles. They default to one iteration and one VU to avoid uncontrolled permanent records. Increase them only against a local disposable test dataset and in small increments.

```powershell
k6 run .\scenarios\parcel-registration.js
k6 run .\scenarios\parcel-lifecycle.js
```

Registration performs a create, same-key/same-payload replay, and same-key/changed-payload conflict. It creates at most one parcel per `K6_REGISTRATION_ITERATIONS` and rejects values over 100; `K6_WRITE_VUS` is limited to 10. Lifecycle creates one unique parcel per `K6_LIFECYCLE_ITERATIONS`, runs the complete OTP collection path, and waits up to `K6_NOTIFICATION_WAIT_SECONDS` (default 60, maximum 120) for its ready notification. Lifecycle iterations are limited to 25 and VUs to 5. Each iteration creates its own parcel and unique idempotency keys. OTPs are held in script memory only, never printed or added to metric tags. There are no wrong-code/brute-force attempts.

Example small bounded parallel registration run (creates exactly 5 new parcel records):

```powershell
$env:K6_REGISTRATION_ITERATIONS = '5'
$env:K6_WRITE_VUS = '5'
k6 run .\scenarios\parcel-registration.js
```

Do not run multiple lifecycle iterations against a pre-existing parcel; the script always registers a fresh parcel. OTP cooldown is not stressed because each lifecycle run uses a unique parcel and requests one OTP.

## Interpreting results

- A threshold failure is a failed test even when k6 exits after completing the script. Review threshold output and the `checks` rate.
- `http_req_failed` excludes expected 401 login rejection in the auth scenario and expected 409 idempotency conflict in the registration scenario; those are asserted explicitly by checks. They still appear in `api_errors` status breakdowns.
- Compare endpoint `name` groups to locate slow routes. RPS is reported as `http_reqs` rate; dropped iterations indicate that scheduled load could not be started in time.
- This project defines a 500 ms read p95 target and <1% unexpected HTTP failure target, not a performance SLA. Record machine, backend readiness, dataset size, profile, and result file with each run. Do not infer 100-VU performance without actually running `LOAD_PROFILE=target`.

## Test data and cleanup

Put only non-secret, locally generated test fixtures in `data/`; this suite currently needs no checked-in fixture files. Test accounts must be provisioned separately. Registration and lifecycle scenarios persist test parcels, and the API has no parcel deletion endpoint. Use clearly recognizable `k6 local ...` descriptions, keep write iteration counts low, and retain or archive these records according to project policy. Do not truncate tables, delete databases, or reset the PostgreSQL volume. No cleanup API is invented here.

Do not check in `.env` files, credentials, JWTs, generated secret values, or `results/*.json` reports.

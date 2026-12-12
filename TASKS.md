# Development Checklist

## Audit

- [x] Map repository architecture and existing features.
- [x] Record confirmed defects, risks and priorities in `PROJECT_AUDIT.md`.
- [x] Create development branch `security-hardening`.

## P0 Security

- [x] Derive user identity from authenticated database principal; enforce ownership/admin/employee authorization on Java APIs.
- [x] Require strong non-default JWT signing key.
- [x] Authenticate internal service calls to Python, .NET and PHP reporting; PHP is exposed to the admin only through Java proxy.
- [x] Protect PHP reporting endpoint.
- [x] Add Java login and password-reset request rate limits (per-process in-memory windows).
- [x] Add regression tests for invalid tokens, token/database role mismatch, and complaint ownership.

## P1 Workflow and data

- [x] Make manual and automatic assignment transactional/idempotent with PostgreSQL locks and a unique complaint index.
- [x] Define supported complaint/assignment transitions including reopen/reassignment behavior.
- [x] Add safe migration SQL and read-only schema/duplicate preflight scripts; actual database apply/rollback validation remains outstanding.

## Delivery and verification

- [x] Add root Docker Compose and safe `.env.example`.
- [x] Add additive Java Flyway schema and .NET uniqueness migration configuration.
- [x] Add Java security regression tests and Python classification/input/auth tests; live cross-service integration and browser E2E remain blocked by unavailable runtimes/daemon.
- [x] Add GitHub Actions CI.
- [x] Run available builds, lint and tests and record results (results below).
- [x] Update README, `TEST_CASES.md`, and production deployment documentation.
- [ ] Prepare a pull request when remote access is available.

## Verification results

- Java `mvn test`: **12 tests passed**, including 3 token/role/ownership regression cases.
- .NET `dotnet build --no-restore`: **succeeded**, 0 warnings, 0 errors.
- Latest .NET build after health endpoint/container readiness updates: **succeeded**, 0 warnings, 0 errors.
- Frontend `npm run lint` and `npm run build`: **both succeeded**.
- Python pytest suite added and CI now runs it; local execution is blocked because no `python`/`py` runtime is available and Docker daemon is unavailable.
- PHP syntax checks not run because PHP is unavailable and Docker daemon is unavailable.
- Java Flyway migration: test suite passed with new dependencies; production migration baseline is manual and documented.
- Docker Compose configuration: **validated** with temporary values; Docker daemon unavailable, so no container builds/starts or browser E2E ran.
- Java runtime image now includes `curl` required by its Compose health check; idempotent complaint retries reattempt assignment when the persisted complaint is still OPEN.
- Final `git diff --check`: **clean**; secret scan found no committed `.env` files or credential assignments.
- Regression/build checks repeated before Phase 2 commit: Java 12/12, .NET build 0 warnings/errors, frontend lint/build pass, Compose config pass.

# SmartServiceX Phase 2 Report

Branch: `security-hardening`
Checkpoint commit: `22b0bee` (`chore: checkpoint security hardening baseline`)
Phase 2 changes are committed and pushed after regression checks; see the latest branch history.

## Completed

- Added Java `UserPrincipal` containing user ID, current database role and employee mapping. Admin links employee accounts only when the email matches the .NET employee record; mapping is unique.
- Employee dashboard now requests `/api/assignments/mine`. Employee status changes are checked against the mapped employee ID in Java and .NET. Admin-only manual assignment and report proxy are in place.
- Python, .NET and PHP reporting require the shared internal token on protected routes. PHP report access is proxied by the Java admin endpoint so the browser does not receive the internal token.
- Added bounded in-process login and password-reset request throttles.
- Added complaint idempotency key support, idempotent auto-assignment response behavior, input/status transition validation and reopen/reassignment path.
- Same-key complaint retries now reattempt downstream assignment when an earlier attempt persisted the complaint in OPEN state.
- Added `curl` to the Java runtime container because its Compose health check invokes curl.
- Updated React auth/context loading and dashboard effect cleanup; lint rules remain enabled.
- Added Python pytest cases, Java security/ownership regression tests, PHP syntax and Compose validation CI jobs, read-only SQL inventory/duplicate checks, health routes and migration procedures.`n- CI runs the Python pytest suite, and `AGENTS.md` records branch, validation, secret-handling and production-safety workflow.

## Modified files

- Java backend: security principal/filter, user mapping, complaint/assignment/report controllers and services, entity/repository, rate limits, Flyway config/migrations and tests.
- .NET: assignment ownership/status/locking behavior, employee query, migration snapshot, health endpoint.
- Python: health endpoint and pytest suite.
- PHP: internal token auth, health behavior, report endpoint protection.
- Frontend: context/hook split, route imports, employee-scoped assignment fetch, admin report proxy, dashboard request cleanup.
- Delivery/docs: Compose health/readiness config, CI jobs, schema preflight SQL, README, audit/checklist/test cases.

## Test results

- Java `mvn test`: 12 passed, 0 failures/errors.
- .NET build: succeeded, 0 warnings/errors.
- Frontend `npm run lint`: succeeded.
- Frontend `npm run build`: succeeded.
- Compose `config --quiet`: succeeded with temporary validation environment values.
- `git diff --check`: clean after whitespace cleanup.
- Secret scan: no tracked `.env` files; `.env.example` contains placeholders only.`n- Repeated before commit: Java 12 tests pass, .NET build succeeds with no warnings/errors, frontend lint/build pass, Compose config passes.

## Not run / blocked

- Python tests and PHP syntax validation: host runtimes unavailable; Docker daemon unavailable to use containers.
- Container builds, full service startup/integration, browser E2E/Playwright, and live API tests: Docker daemon unavailable; no E2E framework existed initially.
- PostgreSQL migration apply/rollback: temporary PostgreSQL cluster initialized, but Windows `pg_ctl` could not start due to sandbox restricted-token errors. Production database was not accessed.
- Local Python/PHP checks remain unavailable because host runtimes and Docker are unavailable.

## Remaining risks and recommended next phase

- Current login/reset rate limits are per-process memory; use shared Redis or a database-backed limiter before horizontally scaling, if an approved infrastructure choice is available.
- Shared internal token provides service authentication but is not mTLS; keep assignment, Python and PHP services on private networking, rotate the token, and use TLS across hosts.
- Review legacy Java schema and baseline Flyway before rollout. Run the duplicate assignment SQL and resolve any rows only through a reviewed data-preserving plan before applying the unique index.
- Add PostgreSQL-backed integration tests for assignment contention, status synchronization and migrations; add Playwright tests for role journeys once Docker/app startup is available.
- Continue by validating all migration scripts on a disposable PostgreSQL instance, starting the complete Compose stack, fixing any integration failures, and review the pushed branch before merge.

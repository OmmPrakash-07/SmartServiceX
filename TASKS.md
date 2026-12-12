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
- [ ] Prepare a pull request after the follow-up branch CI run and Phase 3 review.

## Phase 3 integration

- [x] Verify current branch, remote, secrets/templates and generated build paths; checkpoint Phase 2 and push to `security-hardening`.
- [x] Add future-session branch, validation and secret-handling rules in `AGENTS.md`.
- [x] Add Python pytest import-path configuration identified by GitHub Actions and verify it passes in GitHub Actions.
- [x] Fix Admin Dashboard refresh callback and guard duplicate complaint submissions with the API idempotency key.
- [ ] Verify Docker Compose containers, readiness, and service-to-service APIs (Docker Desktop daemon is blocked by Windows service access).
- [ ] Apply/rollback Java Flyway and .NET EF migrations against a disposable PostgreSQL database; inspect duplicates and constraints.
- [x] Add .NET transition-policy unit tests and Playwright desktop/mobile route plus optional registration/login specs; GitHub Actions protected-route browser smoke passed on commit `75658fd`.
- [ ] Complete live frontend API, admin provisioning, employee availability and profile management review.
- [x] Expose owner close/reopen actions on complaint details and synchronize close to the assignment service.
- [x] Make Admin Complaints show all complaints and correct the availability navigation target.
- [x] Add admin manual assignment/reassignment controls and transactional reassignment of the existing unique complaint assignment.
- [x] Create `LOCAL_SETUP.md`, `INTEGRATION_TEST_REPORT.md`, and `PHASE_3_REPORT.md`.
- [x] Configure development-only .NET migration application for disposable Compose; production remains explicit-migration only.
- [x] Route PHP `/health` to its health handler in the Apache container.

## Verification results

- Java `mvn test`: **13 tests passed**, including token/role/ownership and owner-close assignment synchronization cases.
- .NET `dotnet build --no-restore`: **succeeded**, 0 warnings, 0 errors.
- Latest .NET build after health endpoint/container readiness updates: **succeeded**, 0 warnings, 0 errors.
- Frontend `npm run lint` and `npm run build`: **both succeeded**.
- Python pytest suite: **passed in GitHub Actions**; local execution is blocked because no `python`/`py` runtime is available.
- PHP syntax checks: **passed in GitHub Actions**; PHP runtime is unavailable locally.
- Java Flyway migration: test suite passed with new dependencies; production migration baseline is manual and documented.
- Docker Compose configuration: **validated** with temporary values; Docker daemon unavailable, so no container builds/starts or browser E2E ran.
- Java runtime image now includes `curl` required by its Compose health check; idempotent complaint retries reattempt assignment when the persisted complaint is still OPEN.
- Final `git diff --check`: **clean**; secret scan found no committed `.env` files or credential assignments.
- Regression/build checks repeated before Phase 2 commit: Java 12/12, .NET build 0 warnings/errors, frontend lint/build pass, Compose config pass.
- Post-push CI exposed a pytest import-path failure; explicit pytest configuration fixed it. The follow-up run passed all six jobs. Static review also found and fixed Admin Dashboard refresh passing the click event as an Axios signal, and duplicate complaint submission is now guarded with an idempotency key.
- Commits `0c675b2` and `fba1e95` were pushed to origin. GitHub Actions for `fba1e95` passed Python, PHP, Compose validation, Java, .NET build and frontend jobs.
- Docker Desktop service could not be started due Windows access permissions. Local PostgreSQL remains untouched because credentials were not configured; Python/PHP are not installed on PATH.
- Added .NET assignment transition-policy tests and frontend Playwright route/registration specs. .NET test project passed 9/9 in the previous local run; Playwright test discovery lists 4 browser tests, but local browser launch hangs before assertions. Registration test requires an isolated API via `E2E_API_BASE_URL` and was not executed.
- GitHub Actions run `49028123963` for `75658fd` passed all seven jobs, including the Playwright protected-route smoke job and .NET tests. The later `.gitignore`-only commit `7577f89` did not trigger another run.
- Follow-up .NET build and Compose syntax passed after development migration/readiness updates; runtime/container behavior still awaits Docker.
- Latest lifecycle changes passed 13 Java tests, .NET build (0 warnings/errors), frontend lint/build, and Compose config validation.

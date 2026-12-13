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

## Phase 4 — integration and documentation (2026-12-13)

- [x] Inspect branch, remote, ignored secrets, and local changes; confirm the empty `python-service/tests/__init__.py` is unnecessary for pytest discovery and leave the pre-existing untracked file untouched.
- [x] Inspect Docker daemon and existing containers; leave unrelated containers and all existing volumes untouched.
- [x] Build/start isolated `smx-phase4` Compose stack; all six services reported healthy. `.env` contains random development-only values and is ignored.
- [x] Add React frontend to Compose with a health endpoint and SPA fallback; add build-context ignores.
- [x] Add Spring Boot Flyway starter and Compose-only baseline version 0 for the EF-created shared development schema.
- [x] Validate EF/Flyway startup on disposable PostgreSQL; validate Java migrations on a fresh disposable database; verify unique indexes and run duplicate-assignment SQL (zero rows).
- [x] Run live API complaint lifecycle: registration/login, Python classification, persistence, auto assignment, employee acceptance/resolution, owner close/reopen, admin reassignment, idempotent retry, ownership/RBAC denial, and PHP reporting.
- [x] Upgrade compatible frontend dependencies; `npm audit` reports zero advisories; lint and production build pass.
- [x] Run Java tests (14/14), .NET status policy tests (9/9), Python pytest (3/3 in container), PHP syntax checks (3 files), and frontend lint/build.
- [x] Disable unused Spring Basic/form login and its generated fallback account; prior generated credential was denied with HTTP 401. Disable Open Session in View.
- [x] Rewrite README and add Phase 4, security, database, and E2E reports.
- [x] Add frontend npm audit and Docker Compose image build steps to CI workflow.
- [ ] Complete Playwright assertions locally (browser test process hung before assertions); rerun in CI.
- [x] Validate GitHub Actions run `49035792459` for `b8cad42`; all seven jobs passed (Java, .NET build/tests, Python, PHP syntax, frontend audit/lint/build, Compose image build, and Playwright protected-route smoke).
- [x] Validate follow-up GitHub Actions run `49035987026` for `b15ef19`; all seven jobs passed again.
- [ ] Complete user profile editing and employee availability UI/API proxy.
- [ ] Implement durable outbox/reconciliation for cross-service eventual consistency.
- [ ] Complete online Java/.NET/Python dependency advisory scans; NuGet advisory feed and Docker registry TLS are inaccessible here.
- [x] Review final staged diff/secrets and commit Phase 4 as `b8cad42`; push to origin and verify the remote ref matches.

## Phase 5 â€” functional completion and reliability (in progress)

- [x] Verify local `security-hardening` is at `4c92acfd36c9029171c5f259a7119f0f7856de80`, matching `origin/security-hardening`; preserve the pre-existing untracked `python-service/tests/__init__.py`.
- [x] Add authenticated self-profile read/edit, optional phone contact, duplicate email handling, and current-password verified password change with token-version invalidation; add additive Flyway V3 migration.
- [x] Add employee-self availability/profile proxy endpoints; derive employee identity only from linked JWT principal; prevent marking availability true while active assignments exist.
- [x] Add responsive profile form with loading/success/error states and employee dashboard availability indicator.
- [x] Run Java profile regression tests (17/17) and verify Flyway V3 applied to PostgreSQL 16 development database.
- [ ] Implement transactional outbox, retry worker, stale-event protection and reconciliation; run distributed failure/restart tests.
- [ ] Complete admin filters/search/pagination and role-specific browser journeys.
- [x] Configure workspace browser discovery and pass desktop/mobile protected-route smoke; authenticated role journeys remain open.
- [ ] Complete dependency advisory scans where feeds/runtimes are available; NuGet feed currently unreachable over TLS.
- [x] Rebuild/start the isolated Compose project with approved Docker access; runtime-verify Java auth/profile behavior and migration.
- [ ] Update phase reports and run commit/push/CI review after each verified implementation group.

## Phase 5 environment and validation notes

- Docker required approved execution; daemon v29.7.2 became available. Existing `smx-phase4_postgres_data` was preserved. All six project containers now report healthy after rebuilding.
- Maven tests pass 17/17 with workspace-local `.m2/repository`; dependencies downloaded successfully from Maven Central.
- Flyway V3 applied successfully on PostgreSQL 16.15; Java logs validated four migrations and advanced schema to V3.
- Live Java checks pass: profile GET/PUT, phone update, duplicate email returns 409, password change, old JWT returns 401, and login with the new password succeeds.
- Workspace Chromium launches independently. Protected-route tests pass desktop and mobile using the workspace browser cache; teardown is slow under this runner.
- Frontend `npm.cmd run lint` and `npm.cmd run build` pass after profile/availability changes.
- .NET tests pass 10/10. NuGet advisory query reported NU1900 because the service index is unavailable. TLS verification was not disabled.

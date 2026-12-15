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
- [ ] Complete transactional outbox guarantees: lifecycle state events and version-aware downstream writes are missing; finish retry worker, stale-event protection and reconciliation. Create-assignment outage/restart behavior has been exercised.
- [ ] Complete admin filters/search/pagination and role-specific browser journeys.
- [x] Configure workspace browser discovery and pass desktop/mobile protected-route smoke; authenticated role journeys remain open.
- [ ] Complete dependency advisory scans where feeds/runtimes are available; NuGet feed currently unreachable over TLS.
- [x] Rebuild/start the isolated Compose project with approved Docker access; runtime-verify Java auth/profile behavior and migration.
- [x] Implement initial PostgreSQL outbox V4, scheduled Java worker, leased `SKIP LOCKED` claims, idempotent assignment handling, capped exponential retries, admin dead-event retry and reconciliation scans.
- [x] Validate V4 on fresh and representative existing disposable PostgreSQL databases; exercise outage/restart, lease recovery, duplicate delivery, concurrent claim locking, stale-event no-op and unique assignment count in `smx-phase4`.
- [x] Run complete Java suite after JSONB mapping fix: 22 tests passed, 0 failed.
- [ ] Close outbox safety gaps found in review before commit: event ordering currently supersedes older lifecycle versions, Java/.NET check-and-write is not atomic across services, and PostgreSQL concurrency coverage is outstanding.
- [ ] Phase 5 versioned lifecycle implementation is in progress and unverified; complete concurrency tests, migrations, full lifecycle and reliability checks before treating outbox as ready.
- [x] Fix confirmed CI browser-path mismatch on separate branch `fix/playwright-ci-browser-path`; install/test paths align and failure artifacts are retained. Local checks passed; Actions/PR review unavailable in current credentials context.
- [ ] Update phase reports and run commit/push/CI review after each verified implementation group.

## Phase 5 environment and validation notes

- Docker required approved execution; daemon v29.7.2 became available. Existing `smx-phase4_postgres_data` was preserved. All six project containers now report healthy after rebuilding.
- Maven tests pass 17/17 with workspace-local `.m2/repository`; dependencies downloaded successfully from Maven Central.
- Flyway V3 applied successfully on PostgreSQL 16.15; Java logs validated four migrations and advanced schema to V3.
- Live Java checks pass: profile GET/PUT, phone update, duplicate email returns 409, password change, old JWT returns 401, and login with the new password succeeds.
- Workspace Chromium launches independently. Protected-route tests pass desktop and mobile using the workspace browser cache; teardown is slow under this runner.
- Frontend `npm.cmd run lint` and `npm.cmd run build` pass after profile/availability changes.
- .NET tests pass 10/10. NuGet advisory query reported NU1900 because the service index is unavailable. TLS verification was not disabled.
- 2026-12-14: corrected stale Java `AssignmentClient` test calls, fixed a duplicate `ComplaintService.updateStatus` overload and missing outbox import, then ran clean Java tests: **23/23 passed**. Added duplicate command delivery coverage with a stable lifecycle version and idempotency key.
- 2026-12-14: explicit .NET test run blocked before test discovery: user-level NuGet config access denied; isolated workspace config then failed restore with NU1301 TLS authentication and replaced the test project's assets with a failed restore state. No .NET test counts are reported.
- 2026-12-14 review: outbox remains not deploy-ready. Worker latest-version comparison can supersede earlier lifecycle events; cross-service atomicity and PostgreSQL migration/concurrency verification are still open. Sandbox `git fetch origin` failed opening `.git/FETCH_HEAD` (access denied); operator previously confirmed fetch success outside this sandbox.

## Version ordering continuation (2026-12-14)

- Java clean suite: **24 passed, 0 failed, 0 errors, 0 skipped**.
- .NET explicit test project: **10 passed, 0 failed, 0 skipped**; service build succeeded with 0 warnings/errors. Existing global package cache worked with an isolated workspace NuGet config. NuGet vulnerability metadata still warns NU1900.
- Implemented ordered per-complaint event claiming, first-class idempotency key storage, distinct assignment-intent/lifecycle event types, removal of latest-version event dropping, exact-next-version .NET enforcement, and lifecycle status mapping for RESOLVED/COMPLETED.
- Added additive Flyway V5 to persist event idempotency keys and enforce unique complaint/version stream positions. V5 has **not** been applied or tested against PostgreSQL.
- Frontend lint/build passed; Playwright discovered 4 tests but browser assertions were not run. Python/PHP were unavailable. PostgreSQL connection needs an unconfigured password; Docker access was denied.
- The stream design and current limits are documented in `DISTRIBUTED_RECOVERY.md`. Outbox remains not deploy-ready pending actual PostgreSQL and .NET API concurrency/recovery tests. No commit/push/PR.

## Final reliability verification (2026-12-14)

- [x] Rebuilt and recreated Java, .NET, Python, PHP, and frontend services in isolated Compose project `smx-phase5`; all six containers reached healthy status. Confirmed database volume is `smx-phase5_postgres_data`; preserved `smx-phase4_postgres_data`.
- [x] Java clean tests: 24 passed, 0 failed/errors/skipped. .NET test project: 10 passed, 0 failed/skipped. .NET build passed. Python container test run: 3 passed. PHP syntax checks: all 3 files passed. Frontend lint/build passed; `npm audit --audit-level=high` reported 0 vulnerabilities.
- [x] Fresh migration history V0–V5 is present in the disposable PostgreSQL database. Previously exercised claim locking, gap blocking/repair, retry/restart lease reclaim, duplicate delivery, and lifecycle requests. Latest live database shows complaint 5 version 6 assignment and Java desired state agree after admin reassignment.
- [ ] Close/reassign race, worker crash after downstream commit before Java acknowledgment, comprehensive reconciliation, representative pre-existing schema/restore validation, and broad authenticated role browser journeys remain unverified.
- [ ] Playwright: 2/4 passed (desktop/mobile protected routes); registration/login failed on both projects after submission returned a registration validation error. Failure traces and screenshots are present under `frontend/test-results/`; E2E is not passing.
- [ ] Python tests were run in a disposable container; local `.venv` references a missing interpreter. Advisory coverage is partial: npm 0 findings; NuGet NU1900 feed warning; Java/Python advisory scans unavailable; PHP has no Composer manifest.
- [ ] Keep Phase 5 not deploy-ready. Do not commit or push until remaining concurrency, reconciliation, migration, and browser failures are resolved and relevant checks pass.

## Targeted reliability continuation (2026-12-14)

- [x] Root cause of desktop/mobile registration failure: browser origin was `http://127.0.0.1:5173`, but the Java CORS allowlist was `http://localhost:5173`. Trace showed a valid JSON payload (`name`, unique `email`, `password`, `role: USER`) and POST `net::ERR_FAILED` with no HTTP response. OPTIONS from localhost returned 200 with the allow-origin header; 127.0.0.1 returned 403.
- [x] Playwright default origin now matches configured frontend URL (`localhost`); registration spec asserts the actual POST returns HTTP 201. Registration/login passed separately on desktop and mobile, then all 4 existing Playwright tests passed. Four UUID-addressed test users were removed from the disposable database after the run.
- [x] Java stale retry guard: read downstream assignment version before admin requeue. A v1 dead event with downstream v5 now returns HTTP 409 and leaves the event DEAD with attempts unchanged. Added worker regression coverage; clean Java suite is now **25 passed, 0 failures/errors/skips**.
- [ ] Complaint 1 is not automatically reconciled: its v1 desired assignment requests Customer Support, while the existing .NET assignment is Finance at version 5 (`IN_PROGRESS`, last command `REOPENED`). Assignment existence alone is insufficient proof that the requested effect occurred. The event remains DEAD; stale retry is safely blocked. A complete audited manual state-repair command is still needed.
- [ ] Reassignment/closure stress race and the real worker-crash-after-downstream-commit test remain unrun.
- [x] A custom-format backup of the disposable PostgreSQL DB restored into a separate temporary DB; checks showed 5 complaints, 14 outbox rows, Flyway V0–V5, and .NET migrations including lifecycle version metadata. Temporary restore DBs and dump files were removed. Existing volumes were preserved.
- [x] `pip-audit` found 16 findings in pytest 8.3.5 and Starlette 0.46.2. Updated FastAPI/Starlette/Pytest pins to 0.168.0/1.10.0/9.0.3; Python tests pass 3/3 and the pinned requirements audit reports no known vulnerabilities.
- [x] NuGet advisory check passed with current nuget.org source: no vulnerable packages. npm audit reports zero vulnerabilities. Docker Scout scan is blocked because Docker Scout requires Docker account sign-in. Java advisory scan remains unverified.
- [ ] Representative legacy-schema migration test remains open. No Git commit, push, CI run, or PR was created.

## Final targeted rerun (2026-12-14)

- Java: clean suite **25/25** after adding the stale retry regression. .NET: **10/10**, build succeeded. Python: **3/3** on upgraded pins; pip-audit reports no known vulnerabilities. PHP syntax: **3/3**. Frontend lint/build and npm audit pass (0 findings). Playwright: **4/4** on the full desktop/mobile suite.
- Reassignment/closure was raced against the live API four times on the disposable fixture. Each owner close returned 200, each admin reassignment returned 400. After events settled, Java and .NET both showed CLOSED at the same version, one assignment, and all corresponding lifecycle events COMPLETED.
- Ambiguous downstream commit/restart was exercised by stopping Java after the downstream close commit, setting its completed event to an expired processing lease in the disposable DB, and restarting Java. .NET idempotently replayed the same lifecycle command; Java acknowledged the event; assignment count remained one and both sides remained CLOSED at v21.
- Complaint 1 remains explicitly unresolved: v1 desired assignment requests Customer Support; downstream v5 is Finance / IN_PROGRESS / REOPENED. The admin retry guard returns 409 and leaves DEAD status/attempts unchanged. No unsafe DB patch or retry was used.
- A temporary PostgreSQL backup restored successfully with matching row and migration-history checks. The `smx-phase5` Compose services are healthy; `smx-phase4_postgres_data` remains untouched.
- Remaining gates: implement audited manual reconciliation for complaint 1, representative legacy-schema migration, Java dependency advisory scan, Docker Scout sign-in, and make the live race/crash scenarios repeatable automated integration tests. Changes remain uncommitted and unpushed.

- Reconciliation root cause documented: dead events are ignored by the current scan, same-version uniqueness prevents queueing a repair, and the old scan did not compare downstream lifecycle metadata. Version metadata is now returned and stale retry is blocked; controlled manual reconciliation remains not implemented.
- Java OSV scan could not run because GHCR image pull failed TLS decoding; Docker Scout requires login. No Java/container security result claimed.

## Audited reconciliation continuation (2026-12-14)

- [x] Added admin-only read-only preview at `GET /api/admin/recovery/events/complaints/{complaintId}/preview`. It returns Java and assignment lifecycle snapshots, all outbox history, a state fingerprint, a diagnosis/proposal, and SHA-256 fingerprints rather than raw idempotency keys. No service state is changed by preview.
- [x] Diagnosis distinguishes missing assignment, conflicting assignment decision, unmatched downstream command, lifecycle-version divergence, unapplied outbox event, and consistent state. DEAD events remain visible and are not removed.
- [ ] Complaint 1 remains `MANUAL_REVIEW_REQUIRED`: v1 requests Customer Support but .NET v5 belongs to Finance, and the intermediate command history is absent. No eligible Customer Support employee was present in the disposable database. No repair was approved or applied.
- [x] Added a durable Java audit workflow limited to the server-selected `BLOCKED_MANUAL` disposition: `PROPOSED` requires a separate admin approval, approval and execution recheck the preview fingerprint, execution is idempotent, and stale state cancels the operation. The blocked outcome does not change either service's business data or resolve/supersede the DEAD event.
- [x] Added recovery operation lookup/history/cancel endpoints and audited requester, approver, executor and canceller IDs/timestamps. Raw idempotency keys are not returned.
- [x] Clean disposable PostgreSQL accepted the V1–V6 SQL sequence, including V6 constraints and indexes. This was a direct SQL migration test, not Flyway history validation and not a representative legacy migration test.
- [ ] No .NET recovery mutation endpoint was added because no safe mutation exists for complaint 1. Repair-capable two-service prepare/commit, cross-service crash recovery, and actual API integration tests remain blocked. No Git commit, push, CI run, or PR.
- [x] Java clean suite: **34 passed, 0 failed, 0 errors, 0 skipped** across Surefire reports, including the new H2-backed operation API test. .NET: **10 passed, 0 failed, 0 skipped**; NU1900 advisory metadata warning remains.
- [x] Added an H2-backed application/API test for administrator preview, proposal, separate-admin approval, BLOCKED_MANUAL execution, audit fields, and unchanged Java complaint/outbox state: **1 passed**. This uses a mocked .NET read and does not claim distributed PostgreSQL integration.
- [x] Explicit .NET test project: **10 passed, 0 failed, 0 skipped**; NU1900 still reports unreachable NuGet advisory metadata. Python disposable-container tests: **3 passed**; PHP syntax: **3/3**; frontend lint/build passed; npm audit reports 0 vulnerabilities.
- [x] Elevated read-only Docker status query reports six existing `smx-phase5` services healthy. The images were not rebuilt; database volume preserved.
- [x] Final clean Java rerun after blocking terminal re-approval: **35 passed, 0 failed, 0 errors, 0 skipped**. `git diff --check` passed.
- [ ] Rebuild/recreate Java and .NET services remains blocked by base image pulls progressing only a few MB over roughly 20 minutes; build was stopped and existing containers/volumes remain untouched. Live workflow verification, real PostgreSQL approval/recovery tests, Java advisory scan, CI and PR remain open.

## Verification continuation (2026-12-15)

### Current-source reliability verification (2026-12-15)

- [x] Corrected authenticated complaint status transitions so `RESOLVED` from `IN_PROGRESS` is accepted and persisted through the lifecycle outbox; added a regression test.
- [x] Outbox auto-reconciliation now treats a `DEAD` desired-assignment event as quarantined work and does not enqueue replacement assignment work around it.
- [x] Added repeatable disposable-Compose API integration script. Latest run: **25 checks passed, 0 failed**, including authorization, two-admin approval, stale preview/execution, approval/cancellation races, restart persistence of `BLOCKED_MANUAL`, .NET duplicate/version-gap/stale-command behavior, and full assignment/progress/resolve/close/reopen/reassign synchronization.
- [x] Fresh Java clean tests: **40 passed, 0 failed, 0 errors, 0 skipped**. .NET explicit project: **10 passed, 0 failed, 0 skipped**.
- [x] Python tests **3 passed** from read-only mounted source (using the cached Python image's installed dependencies; the changed `requirements.txt` was not reinstalled); PHP syntax checks **3/3**; frontend lint/build passed; `npm audit` reported **0 findings** at moderate threshold; Playwright desktop/mobile **4/4 passed** against isolated current-source Java.
- [x] Rebuilt and exercised an isolated current-source Java image (manifest `sha256:d43c07aff4f112e7f0a7185daa57902de227452fb61c8dbfa478e8bd73a2d5d1`), current-source .NET service and frontend image. All six isolated Compose services became healthy. The original six `smx-phase5` containers remain healthy and still use older application images; do not treat them as current-source deployments.
- [ ] Full automated distributed fault matrix remains open: worker crash after .NET commit and before Java acknowledgement, ambiguous response replay, lease-expiry recovery, concurrent PostgreSQL `SKIP LOCKED` worker claims, and deterministic reassignment/closure race are not covered by the new 25-check script.
- [ ] Java, Python, and container advisory coverage remains incomplete. `dotnet list package --vulnerable` reported no vulnerable packages from its configured source, but NU1900 shows the restore advisory feed was unavailable. TLS verification was not bypassed. Python audit tooling is unavailable and Docker Scout scan was blocked by automatic review due external metadata egress. `npm audit` is the only fresh complete advisory result. The current Compose Python image also does not reflect the changed requirements file.
- [ ] Complaint 1 remains unchanged and requires manual review; `BLOCKED_MANUAL` is an audited hold, not a cross-service repair. Phase 5 remains **not release-ready** until the fault-injection matrix, advisory coverage, and remaining migration/restore checks are automated and verified.

### GitHub delivery (2026-12-15)

- [x] Fetched `origin/main` at `43eac813acb609b6bc58066b29ab1ec9c91e7eb8`; created `phase5-reliability-review` from that commit and preserved the prior working diff in a retained stash during branch creation.
- [x] Committed and pushed Phase 5 work: `98391141` (`feat: add audited Phase 5 complaint recovery`), `54f25c1` (PowerShell Core response parsing), `ac0e306` (stale-state diagnostics), and `49ca74a` (PowerShell 7 non-throwing HTTP errors). Latest verified remote head at time of report: `49ca74af5bc92633572644e81af6a1fbaae76ac2`.
- [x] Opened [draft PR #6](https://github.com/OmmPrakash-07/SmartServiceX/pull/6) targeting `main`; no merge or deployment performed.
- [x] Latest GitHub Actions run `49401519092`, attempt 2, passed **7/7 jobs**, including Docker Compose and all 25 PostgreSQL-backed integration checks. Attempt 1 exposed a PowerShell Core response-body issue; attempt 2 passed after the helper fix. A separate retry succeeded after a transient Maven Central HTTP 429.
- [ ] Keep PR in draft until the remaining worker crash/lease/claim concurrency matrix and security advisory coverage are completed.

This continuation tested the current uncommitted source and preserved all existing Compose volumes. The six existing `smx-phase5` containers remained healthy but still run their earlier images. Docker Hub returned an HTTPS/TLS protocol error for the Eclipse Temurin manifest and the .NET SDK-stage transfer had stalled previously. Current-source Java and .NET test sidecars were built from the locally built Java artifact and .NET publish output over compatible cached runtimes; these sidecars are not the six Compose application containers.

- Java clean suite: **35 passed, 0 failed, 0 errors, 0 skipped** (11 Surefire suites).
- .NET explicit test project: **10 passed, 0 failed**. Build succeeded; NU1900 reports the NuGet vulnerability feed could not be reached. TLS verification was not disabled.
- Python: **3 passed** in a disposable container with the source mounted read-only.
- PHP: **3/3 syntax checks passed**.
- Frontend: lint and production build passed; npm audit reported **0 vulnerabilities** at the selected threshold.
- Playwright: **4/4 passed** serially on desktop and mobile against the isolated current-source Java service. An initial parallel run timed out while setting up Chromium pages; serial execution allowed the browser assertions to run.
- Flyway: a real Java startup applied V1–V6 on an empty disposable PostgreSQL database and validated the schema with Hibernate. A database migrated through V5 was then upgraded by startup to V6. The reconciliation indexes and `VARCHAR(64)` fingerprint columns were checked. A V6 custom-format backup restored into a new disposable database; restored schema history ended at V6 with the expected reconciliation and outbox rows.
- Live manual-hold API: unauthenticated access returned 401; USER and EMPLOYEE access returned 403. An admin proposal was idempotent; self-approval was rejected; a distinct admin approved. Execution returned `BLOCKED_MANUAL`, repeated execution was safe, and terminal re-approval returned 409. A stale preview and a state change between approval and execution each caused cancellation with an auditable reason. The operation survived Java restart. In the disposable fixture, complaint business state remained `OPEN:1` and its source event remained `DEAD`.

The hold is a safe disposition and audit record, not a cross-service repair. Complaint 1 in the existing `smx-phase5` database was not changed. It remains a manual-review case; missing history was not fabricated, the downstream version was not decremented, and the DEAD event was retained.

Not verified in this continuation: repeatable database-backed concurrent-approval tests, the full distributed race/crash/reconciliation matrix, rebuilding/recreating all six Compose services from current source, Docker image advisory scanning, and a successful Java dependency advisory feed scan. The six existing containers being healthy does not establish source/image alignment. Java and container advisories remain unverified; NuGet advisory metadata is unavailable. The worktree remains uncommitted and unpushed; no CI run or PR exists. **Phase 5 is not release-ready.**

GitHub check: remote `main` is `43eac813acb609b6bc58066b29ab1ec9c91e7eb8`; remote `security-hardening` remains `2bb0f836d733e1ee723d57a3af32ceebe3aa71ed`. The working tree has local uncommitted Phase 5 changes. The last Actions run on the remote branch commit failed in `frontend-e2e` at the protected-pages Playwright step; other jobs passed. The current local Playwright suite passes 4/4 serially, but no new remote CI run exists. There is no open PR. No fetch/merge/rebase/commit/push was performed, and the local main branch remains behind remote main.

Security scan limits: npm audit reported zero findings; .NET tests emitted NU1900 because NuGet advisory metadata was unreachable. The current Python test image lacks `pip-audit`, so Python advisories were not re-scanned in this continuation (a prior clean scan is documented separately). Java dependency and Docker image advisory scans remain unverified; no TLS checks were bypassed.

## Phase 5 final hardening continuation (2026-12-16)

- [x] Preserved `phase5-reliability-review`, matching remote SHA `c376b06bd53d5fe3408b9c6d4023907bb6ac127e`; preserved the existing stash, second worktree, and unrelated untracked `python-service/tests/__init__.py`.
- [x] Re-ran Java **40/40**, .NET **10/10**, frontend lint/build, and npm audit (**0 findings**). NuGet vulnerability queries for production and test projects report no vulnerable packages over TLS-verified nuget.org.
- [x] Reviewed Actions run `49403031242`: all **7/7 jobs** passed, including Docker Compose **25 checks**, Python **3 tests** after exact pinned requirements installation, and Playwright protected-pages **2 tests**. Earlier full desktop/mobile E2E result is 4/4.
- [ ] Add repeatable distributed tests for lost response, worker crash before acknowledgement, replay, expired lease reclaim, concurrent `SKIP LOCKED` claims, duplicate Java outbox delivery, ordered lifecycle delivery, deterministic reassignment/closure contention, and concurrent assignment uniqueness.
- [ ] Re-run local Docker Compose failure matrix and disposable Flyway V1–V6, V5→V6, V6 backup/restore checks. Local Docker service is stopped and cannot be opened in this environment.
- [ ] Run `pip-audit` against a freshly installed environment; scan Java dependencies with an advisory scanner. Do not send private image metadata to an external scanner without authorization.
- [ ] Keep Draft PR #6 open. Do not merge or mark ready. `BLOCKED_MANUAL` is an audited disposition, not a cross-service repair executor. Complaint 1 remains unchanged. Phase 5 is not release-ready.

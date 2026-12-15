# Phase 5 report

Date: 2026-12-13
Branch: `security-hardening`
Status: in progress

## Completed in this verified slice

- Added authenticated self-profile GET/update endpoints, optional phone contact through additive Flyway V3, duplicate-email `409`, current-password verification, and token-version invalidation on email/password changes.
- Added a responsive profile page and employee dashboard availability/profile presentation.
- Added employee self-service Java proxy endpoints that derive employee identity from the JWT-linked employee record.
- Prevented marking an employee available while active assignments exist. The availability update locks the employee row in a serializable transaction to coordinate with automatic assignment selection.
- Added Java profile service tests and an automatic-assignment availability selection regression check.
- Configured Playwright to locate workspace-local browsers and streamlined protected-route assertions.

## Verification

- Java Maven tests: **17 passed, 0 failed** using workspace-local `.m2/repository`.
- Frontend lint and production build: **passed**.
- .NET tests: **10 passed**; build succeeded with `NU1900` because NuGet's advisory service index could not be reached. TLS checks remain enabled.
- Playwright protected-route smoke: desktop and mobile both passed with Chromium from `frontend/.playwright-browsers`. Test process teardown remains slow in this Windows runner.
- Existing `smx-phase4` Compose project: all six services healthy after rebuilding application images. Existing PostgreSQL volume retained; unrelated containers and volumes were not modified.
- Flyway validated existing migrations and applied V3 on PostgreSQL 16.15.
- Live Java API checks: profile read/edit, phone update, duplicate-email conflict, password change, old token rejection (`401`), new-password login, and Basic auth rejection (`401`) passed.

## Not completed

- Employee-linked profile/availability API was not exercised with a linked employee JWT. Test employee provisioning was blocked by shell quoting in the helper command; no employee provisioning request was sent.
- Transactional outbox/retry worker/reconciliation and distributed failure injection remain open.
- Admin management filters/search/pagination and full user/employee/admin browser workflows remain open.
- Full role-based browser E2E and CI integration remain open.
- Java/.NET/Python dependency advisory scans remain incomplete; NuGet advisory feed is inaccessible. PHP has no Composer dependency manifest.

## Environment and safety

- Docker daemon access required approved execution; read-only inventory showed `smx-phase4` and unrelated projects exited after daemon restart. Only `smx-phase4` was rebuilt/restarted.
- `smx-phase4_postgres_data` was preserved. No `down`, volume deletion, or production resource access occurred.
- `.env`, browser binaries, build output, Playwright traces, and the pre-existing untracked `python-service/tests/__init__.py` were excluded from changes.

## Recovery and CI follow-up (2026-12-13)

- Initial outbox V4 and worker changes exist in the local working tree. The complete Java suite passes 22/22. Disposable PostgreSQL migration checks and isolated Compose outage/restart, lease recovery, duplicate delivery, concurrent claim and stale-event scenarios passed as detailed in `DISTRIBUTED_RECOVERY.md`.
- This recovery implementation is not committed. Review found the worker's pre-call version check is not atomic with .NET assignment creation; the downstream API has no expected-version guard. Complaint lifecycle changes also do not yet emit matching events. These gaps prevent asserting full stale/out-of-order safety.
- The Playwright hotfix branch has commits `475c7aa` and `b5082ac`; local lint/build and focused desktop/mobile protected-page checks passed. CI results and corrective PR creation remain blocked by unavailable GitHub authentication/API access in this execution environment. Compare URL: https://github.com/OmmPrakash-07/SmartServiceX/compare/main...fix/playwright-ci-browser-path?expand=1
- Current execution cannot access Docker Engine or GitHub remote transport (Docker named-pipe permission denied; Git HTTPS reports `SEC_E_NO_CREDENTIALS`). Earlier runtime verification in this session used the isolated development stack and preserved its PostgreSQL volume.

## Git and CI

This report will be updated with the commit, push, and CI run after the verified slice is committed.

## Versioned assignment hardening (in progress)

- Added additive .NET assignment metadata for last applied complaint lifecycle version, idempotency key, and command. Java lifecycle transitions now lock the complaint row and create their outbox record in the same transaction; outbox commands carry the lifecycle version and key to the .NET write boundary.
- This implementation is still partial and is not deploy-ready. It has not compiled or run: local NuGet access failed with `NU1301` because TLS authentication has no credentials, Maven wrapper bootstrap failed because the configured distribution is not present and Maven Central access is unavailable, and Git cannot update `.git/FETCH_HEAD` due to access denied ACLs. GitHub CLI reports no authenticated host.
- The versioned path still needs focused concurrency integration tests, full Java/.NET suite runs, PostgreSQL migration validation, and lifecycle API tests. Do not infer completion from the earlier 22 Java test run or earlier V4 checks; those predate these edits.

## Verification continuation (2026-12-14)

- Corrected stale `AssignmentClient` Mockito expectations and lifecycle/idempotency fixtures. Fixed a duplicate `ComplaintService.updateStatus` overload and missing `OutboxEvent` import exposed by the clean compile.
- `mvn -f backend/pom.xml clean test` with a workspace-local Maven repository passed **23/23** Java tests (0 failures, 0 errors, 0 skipped). Added duplicate-delivery coverage asserting identical version and idempotency key on retries.
- Explicit .NET test execution is blocked before discovery. The sandbox cannot read the user NuGet configuration; an isolated config avoids that ACL but NuGet restore fails with `NU1301` TLS authentication. The attempted restore overwrote the nested test project's assets with a failed/empty restore, so no test counts are available.
- Review found the outbox worker currently checks event version against the aggregate's latest version, which can supersede earlier lifecycle events after a later transition commits. The Java/.NET check-and-write is still not atomic across services, and no PostgreSQL concurrency tests have been run for this versioned implementation. The outbox remains **not deploy-ready**.
- This run did not execute disposable PostgreSQL migration/integration, Docker Compose, .NET, Python, frontend, PHP, or Playwright checks. No commit/push/PR was made. Sandbox `git fetch origin` also remains blocked by `.git/FETCH_HEAD` access denied; operator fetch confirmation predates this run.
- `python-service/tests/__init__.py` remains untouched and untracked.

The earlier paragraphs in this report describe previous verification only; they do not apply to the uncompiled versioned-command edits below.

## Versioned assignment hardening (in progress)

- Added additive .NET assignment metadata for last applied complaint lifecycle version, idempotency key, and command. Java lifecycle transitions now lock the complaint row and create their outbox record in the same transaction; outbox commands carry the lifecycle version and key to the .NET write boundary.
- This implementation is still partial and is not deploy-ready. It has not compiled or run: local NuGet access failed with `NU1301` because TLS authentication has no credentials, Maven wrapper bootstrap failed because the configured distribution is not present and Maven Central access is unavailable, and Git cannot update `.git/FETCH_HEAD` due to access denied ACLs. GitHub CLI reports no authenticated host.
- The versioned path still needs focused concurrency integration tests, full Java/.NET suite runs, PostgreSQL migration validation, and lifecycle API tests. Do not infer completion from the earlier 22 Java test run or earlier V4 checks; those predate these edits.
- `python-service/tests/__init__.py` remains untouched and untracked.

## Event ordering and latest verification (2026-12-14)

- Java owns complaint lifecycle transitions; .NET owns assignment and employee records. Each Java lifecycle transition and its outbox event share one local transaction. .NET applies each event and updates assignment version under a serializable transaction and row lock. No cross-service transaction is claimed.
- Assignment creation is `DESIRED_ASSIGNMENT`; close/reopen/resolution and subsequent state changes are `LIFECYCLE`. Events include ID, complaint ID, aggregate version, type, and idempotency key. Per-complaint claims block later events behind any earlier event that is not completed. Failed or dead predecessors remain visible and block progress instead of being silently skipped.
- .NET now rejects version gaps, stale versions, and duplicate versions with different command identity. Resolve maps to .NET `COMPLETED`. Worker acknowledgment does not increment Java's lifecycle version or emit a feedback event.
- Java clean tests: **24/24 passed**. .NET tests: **10/10 passed**; build: **0 warnings/errors**. Frontend lint/build passed. No PostgreSQL/API concurrency or recovery test was run; outbox remains not deploy-ready pending the distributed verification matrix.
- Restore used a workspace NuGet.Config and existing user global package cache. NU1900 remains because vulnerability metadata service is unavailable. Python/PHP runtimes absent; Docker daemon access denied; PostgreSQL password unavailable. No commit, push, or PR was made.

## Final reliability verification (2026-12-14)

Rebuilt and recreated all five application images (Java, .NET, Python, PHP, frontend) from the working tree. All six Compose services including PostgreSQL reached healthy status. The running database uses the isolated `smx-phase5_postgres_data` volume; `smx-phase4_postgres_data` was preserved. Flyway history reports successful versions 0–5. The database is disposable development data.

Latest test counts: Java clean suite 24/24; .NET explicit test project 10/10; Python container suite 3/3; PHP syntax 3/3; frontend lint and production build passed; npm audit (high severity threshold) found 0 vulnerabilities. .NET build succeeded. NuGet emitted NU1900 because vulnerability metadata could not be fetched.

Playwright ran 4 tests: desktop and mobile protected-route redirects passed. Registration/login failed in both projects: registration submitted but the UI remained on `/register` with a validation error. Screenshots and traces were retained in `frontend/test-results/`. The E2E suite is not passing.

The disposable PostgreSQL history and previous real HTTP/claim tests demonstrate ordered processing, missing-version blocking/repair, duplicate request idempotency, delayed stale rejection, lease reclamation, and concurrent `SKIP LOCKED` claim behavior. Latest complaint 5 state is Java `ASSIGNED`, aggregate version 6; .NET assignment is `ASSIGNED`, version 6, employee 5, one assignment. This confirms the previously pending admin reassignment fixture eventually applied. It does not verify reassignment racing closure.

Still unverified: close/reassign concurrency, process crash after downstream commit and before outbox acknowledgment, full reconciliation from deliberately inconsistent service state, representative legacy schema migration and restore/rollback procedure, and full authenticated user/employee/admin browser journeys. An older fixture in the same disposable database remains inconsistent (complaint 1 has an older pending desired assignment while .NET is already at version 5), demonstrating reconciliation is not yet proven. Therefore Phase 5 is not deploy-ready and no commit, push, or PR was created.

## Targeted continuation (2026-12-14)

Playwright artifacts traced registration failures to a CORS origin mismatch. The form's JSON keys and values were valid (`name`, UUID email, password meeting the 8-character minimum, `role: USER`); Java expects these same fields. The POST to `localhost:8080/api/users` failed in the browser with `net::ERR_FAILED` because Playwright used `127.0.0.1:5173`, while the API allowed only `localhost:5173`. The OPTIONS request was 200 for localhost and 403 for 127.0.0.1. Playwright now defaults to the configured localhost origin and asserts the registration POST returns 201. Desktop, mobile, and the full four-test suite passed. Test accounts were cleaned from the disposable database.

Java added an admin retry guard that checks the downstream assignment version and idempotency key before requeueing a DEAD event. Complaint 1's v1 event is DEAD after 12 HTTP 409s. The .NET assignment is version 5, `IN_PROGRESS`, last command `REOPENED`, and belongs to Finance; the Java event requests Customer Support. The assignment exists, but it does not satisfy the requested department, so automatic reconciliation is unsafe. The live admin retry returns 409 and leaves event status/attempts unchanged. This is safe quarantine, not completed reconciliation; a controlled manual state-repair operation remains open.

Backup/restore test on a temporary PostgreSQL database succeeded. Restored data contained 5 complaints, 14 outbox rows, successful Flyway V0–V5, and the .NET lifecycle migration history. Temporary restore DBs and dumps were removed. Existing Compose volumes were preserved.

Tests after changes: Java 25/25; .NET 10/10; Python 3/3; PHP syntax 3/3; frontend lint/build pass; Playwright 4/4; npm audit zero findings; pip-audit zero findings after dependency updates; NuGet advisory scan found no vulnerable packages. Docker Scout needs account authentication; Java advisory scan was not completed. Reassignment/closure race, actual worker crash after downstream commit, full manual reconciliation, and representative legacy-schema migration are still unverified. Phase 5 remains not deploy-ready.

## Final targeted rerun (2026-12-14)

Registration root cause and fix are detailed in `E2E_TEST_REPORT.md`; full desktop/mobile Playwright now passes **4/4**. Java clean suite is **25/25**, .NET **10/10**, Python **3/3**, PHP syntax **3/3**, frontend lint/build pass, npm audit zero, pip-audit zero after FastAPI/Starlette/Pytest updates, and NuGet advisory check reports no vulnerable packages.

The live close/reassign API race ran four times on the disposable complaint fixture. Each closure returned 200 and competing reassignment returned 400. After workers settled, both stores were CLOSED at a matching version with one assignment, and all events COMPLETED. A worker-restart ambiguity simulation also passed: Java restarted with an expired processing lease after the .NET close had committed; .NET replayed the same idempotency key and Java completed the event without creating a second assignment.

The complaint 1 v1 desired-assignment event remains DEAD at 12 attempts. Its .NET assignment is version 5 and belongs to a different department from the event payload. Safe admin retry now returns 409 without changing the row. This is not fully reconciled; it requires a controlled, audited manual repair. Backup/restore passed on disposable PostgreSQL, with V0–V5 and EF lifecycle migrations present in the restored database.

Still open: manual reconciliation operation and automated repeatable database-backed race/crash regression tests; representative legacy migration; Java advisory scan; Docker Scout requires account sign-in. Not deploy-ready. No commit, push, or PR.

## Reconciliation continuation (2026-12-14)

Added an admin-only, read-only reconciliation preview endpoint. It displays Java and .NET snapshots and every complaint outbox event, compares department/version/command/idempotency metadata, fingerprints the preview state and keys, and classifies unsafe mismatches as manual review. Complaint 1 is still mismatched (Java v1 wants Customer Support; .NET v5 is Finance/IN_PROGRESS with last command REOPENED). The disposable database had no Customer Support employee and Java lacks the intermediate downstream command history. I did not repair complaint 1 because the intended current assignment cannot be established safely.

V6 now records reconciliation proposals, second-admin approvals, execution/cancellation actors, state fingerprints, attempt metadata, and audit timestamps. The only enabled action is server-selected `BLOCKED_MANUAL`: it records an approved hold and never changes Java complaint state, .NET assignment state, versions, or the original DEAD event. Proposal and execution retries are idempotent, and fingerprints are checked again before approval and execution. This is a durable audited disposition, not a business-data repair; no .NET mutation endpoint is exposed because complaint 1's intended assignment cannot be established safely.

Fresh Java suite: **34 passed, 0 failed, 0 errors, 0 skipped** across Surefire reports, including the H2-backed operation API flow. .NET **10/10** (NU1900 advisory-feed warning); Python **3/3**; PHP syntax **3/3**; frontend lint/build passed; npm audit reports 0 vulnerabilities. Direct SQL application of V1–V6 succeeded on a new disposable PostgreSQL instance. This did not validate Flyway history, the existing volume, or legacy migration. The Java and .NET image build remains in progress due very slow base image downloads; services have not been recreated. No live Docker endpoint replacement was completed and complaint 1 was not changed. Cross-service repair integration tests and rollback/recovery evidence remain outstanding. No commit, push, CI, or PR; Phase 5 remains incomplete and not release-ready.

Final rerun after terminal-operation approval guard: Java `mvn clean test` passed **35/35** (0 failures, 0 errors, 0 skipped). `git diff --check` passed. Docker build was stopped after prolonged base-image download stalls (multiple layers had advanced only a few MB after roughly 20 minutes); six existing containers were left untouched. The working tree remains uncommitted.

## Verification continuation (2026-12-15)

### Current-source final reliability pass (2026-12-15)

The isolated `smx-phase5-rc` project used a disposable PostgreSQL database and current Java, .NET, and frontend images. The previously preserved `smx-phase4` and `smx-phase5` database volumes were not targeted. All six isolated services reported healthy. The original six `smx-phase5` services also remain healthy but have older images, so their health does not prove alignment with current source.

- Java clean tests: **40 passed, 0 failed, 0 errors, 0 skipped**. This includes the regression for the authenticated `IN_PROGRESS` → `RESOLVED` route that the live lifecycle exercise found was rejected.
- .NET explicit test project: **10 passed, 0 failed, 0 skipped** (`--no-restore`). NU1900 warns that NuGet advisory metadata could not be fetched.
- Disposable Compose API integration: **25 checks passed, 0 failed**. Includes 401/403 admin gates, separate-admin approval, proposer replay denial, idempotent proposal/execution, stale preview and execution rejection, concurrent approval, approval/cancel race, persisted manual hold after Java restart, full six-event complaint lifecycle through reassignment, and .NET duplicate/gap/delayed-stale version handling.
- Python tests: **3 passed** using a read-only source mount and the cached image's installed packages; the changed Python requirements were not installed and the existing Compose Python image is older. PHP syntax: **3/3**; frontend lint and production build passed; npm audit: **0 findings** at moderate threshold; Playwright: **4/4 passed** serially against the current Java API.
- Regression fixes: `RESOLVED` from `IN_PROGRESS` now passes the authenticated Java lifecycle transition gate. Auto-reconciliation also recognizes a DEAD desired-assignment event as quarantined and does not work around the manual review hold.

The new 25-check run does not cover the full distributed fault matrix. In particular, a true lost HTTP response after .NET commit, worker crash before acknowledgement, expiry/reclaim, concurrent database worker claims with `SKIP LOCKED`, and repeated automated closure/reassignment race iterations remain unverified as automated current-source tests. The earlier live experiments are not counted as automated regressions.

Migration history was already verified in the previous continuation (fresh V1–V6, V5→V6, and V6 backup/restore); it was not rerun in this test pass. `dotnet list package --vulnerable` reported no vulnerable packages from the configured source, but NU1900 indicates feed coverage is limited. Java/Python/container image advisory scans remain incomplete; no TLS checks were disabled. Docker Scout was installed but its private-image scan was rejected by automatic review because of external metadata egress. Complaint 1 remains unchanged and `BLOCKED_MANUAL` represents an audited hold only. **Phase 5 is not release-ready.**

### GitHub delivery result (2026-12-15)

The Phase 5 work is on `phase5-reliability-review`, based on `origin/main` `43eac813`. Commits: `98391141` (implementation), `54f25c1` (PowerShell Core response handling), `ac0e306` (safe stale-state diagnostics), and `49ca74a` (PowerShell 7 non-throwing HTTP response handling). The remote branch SHA was verified as `49ca74af5bc92633572644e81af6a1fbaae76ac2`.

[Draft PR #6](https://github.com/OmmPrakash-07/SmartServiceX/pull/6) targets `main` and remains open and unmerged. GitHub Actions run `49401519092`, attempt 2, passed **all 7 jobs**; its Docker Compose job passed all **25** PostgreSQL-backed API integration checks. The initial CI run found the PowerShell Core response parsing defect; a transient Maven Central HTTP 429 also caused one failed Docker build attempt, and a retry passed. The PR remains draft because the remaining distributed fault-injection and security coverage are release blockers.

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

## Final hardening continuation (2026-12-16)

The checkout remained on `phase5-reliability-review` at `c376b06bd53d5fe3408b9c6d4023907bb6ac127e`; fetch confirmed `origin/phase5-reliability-review` at the same SHA. The existing stash, separate Playwright worktree, and unrelated untracked `python-service/tests/__init__.py` were preserved. No reset, rebase, force-push, or database volume operation was performed.

Fresh local Java tests passed **40/40**; .NET tests passed **10/10** after an isolated workspace NuGet restore. Frontend audit found **0 vulnerabilities**, lint passed, and the production build passed. On this exact SHA, GitHub Actions run `49403031242` passed **7/7 jobs**: assignment service, backend, frontend E2E (**2 passed**), PHP reporting, Docker Compose (**25 checks passed**), frontend, and Python service (**3 passed** after installing pinned `requirements.txt`). Local Compose repeatability was blocked because Docker Desktop's service was stopped and could not be started from this environment.

NuGet restore and both service/test-project vulnerability queries succeeded against nuget.org with TLS verification enabled when network access was allowed. No vulnerable .NET packages were reported. Resolved production direct dependencies: Microsoft.AspNetCore.OpenApi 10.0.12, Microsoft.EntityFrameworkCore 10.0.12, Microsoft.EntityFrameworkCore.Design 10.0.12, Npgsql.EntityFrameworkCore.PostgreSQL 10.0.3, Swashbuckle.AspNetCore 10.2.3. Python CI resolved FastAPI 0.168.0, Starlette 1.10.0, Uvicorn 0.34.0, Pydantic 2.11.3, pytest 9.0.3, and httpx 0.28.1. npm resolved versions are in `frontend/package-lock.json`; audit found no advisories.

The requested failure matrix is not complete. Manual-hold restart and existing duplicate/version checks are covered, but lost-response replay, worker crash before acknowledgement, lease reclamation, competing `SKIP LOCKED` claims, deterministic close/reassign contention, and concurrent active-assignment invariants still need Compose automation. Local Python and Docker were unavailable, so fresh local `pip-audit`, migrations, and restore checks were not repeated. Java advisory scanning and private-image scanning remain unavailable; no private image metadata was sent externally. **Phase 5 remains not release-ready.** `BLOCKED_MANUAL` is an audited disposition, not a cross-service repair executor.

# Integration test report

## Phase 4 update — 2026-12-13

The earlier environment limitation below has been superseded for this execution: Docker was available with elevated execution and the disposable Compose stack ran successfully. The following results apply to Phase 4; older statements remain historical.

- Compose project `smx-phase4`: PostgreSQL, Java, .NET, Python, PHP, frontend all healthy.
- EF and Flyway migrations applied to disposable PostgreSQL. Fresh Java database migration also succeeded. Duplicate assignment preflight returned zero rows; expected unique indexes were present.
- Live service auth verified: internal endpoints returned 401 without the shared token and 200 with it. Owner/admin authorization denials and admin Java-to-PHP reporting were checked.
- Real API lifecycle completed through classification, Java persistence, auto assignment, employee acceptance/resolution, owner close/reopen, and admin reassignment. Idempotent duplicate request returned the existing complaint.
- Java tests: 14 passed; .NET transition tests: 9 passed; Python: 3 passed in the service container; PHP syntax: 3 files clean; frontend lint/build passed; npm audit: 0 vulnerabilities.
- A new Playwright attempt hung before assertions and was interrupted. No Phase 4 browser E2E passed. See `E2E_TEST_REPORT.md`.
- Rebuilding changed application images after Java auth hardening failed while fetching Docker Hub metadata (`HTTP response to HTTPS client`). Current running images predate the final Java auth config edit. Maven tests compile/pass the changed source.
- NuGet advisory feed could not establish TLS authentication. GitHub CLI is not authenticated; Phase 4 Actions result is pending.
- No production database or production service was accessed.

Date: 2026-12-13
Branch: `security-hardening`

## Verified locally

- Java Maven unit/application tests: 13 passed, 0 failures/errors, including owner close and assignment synchronization.
- .NET assignment service: build passed, 0 warnings/errors.
- Frontend ESLint and Vite production build passed.
- Docker Compose configuration parsed successfully using temporary, non-production values.
- GitHub Actions for commit `0c675b2` passed PHP syntax, Compose validation, Java, .NET, and frontend jobs.
- GitHub Actions for `fba1e95` passed all six jobs, including Python pytest after the import-path correction.
- After complaint closure and manual reassignment changes, .NET build, Java tests, frontend lint/build and Compose config passed locally.
- .NET transition-policy tests passed: 9 passed, 0 failed. Playwright lists 4 configured desktop/mobile tests; local focused smoke execution started but hung before assertions. The protected-route browser smoke passed in GitHub Actions.
- GitHub Actions run `49028123963` for commit `75658fd` passed all seven jobs, including the browser smoke job, Java tests, and .NET tests/build.
- Latest local .NET transition tests passed 9/9 and the Release build succeeded; the build emitted NU1900 because the NuGet vulnerability feed was unreachable in this environment.

## GitHub CI failure and follow-up

The Python job on commit `0c675b2` failed during pytest collection because `app` was not on pytest's import path. `python-service/pytest.ini` sets the project root as `pythonpath`; the follow-up GitHub Actions run for `fba1e95` passed pytest. The tests have not been locally run because Python is unavailable on this machine.

## Not verified

### Phase 5 recheck (2026-12-13)

- Docker access required approved execution. The isolated `smx-phase4` stack was rebuilt and all six services became healthy; the existing PostgreSQL volume was preserved.
- Maven tests pass 17/17 from workspace-local `.m2/repository`. Flyway V3 applied successfully on PostgreSQL 16.15.
- Live API verified profile read/edit, phone update, duplicate email 409, current-password change, old JWT rejection, new-password login, and Basic-auth rejection.
- Frontend lint/build pass; .NET tests pass 10/10 and build succeeds. NuGet advisory metadata remains unavailable (`NU1900`).
- Workspace-local Chromium launched and both protected-route projects passed. Employee-linked live API, distributed outage/restart tests, and full role workflows remain unverified.

- Docker Desktop service is installed but stopped. Starting the desktop application did not bring up the daemon; starting `com.docker.service` failed with Windows `Cannot open com.docker.service` access error.
- The PostgreSQL Windows service is running, but read-only database listing requires credentials that are not configured in this environment. It was not used. No local or production database was modified.
- Python and PHP are not installed/on PATH. PHP syntax and Python pytest passed on GitHub Actions.
- Container image builds, service-to-service requests, live API flows, migration apply/rollback, duplicate-record preflight, Playwright workflows, and mobile/desktop browser behavior were not executed.
- Local Playwright cannot currently complete browser assertions; its protected-route smoke passed in GitHub Actions. The E2E registration/login spec also requires a separate disposable backend URL and was not executed.
- After enabling development-only EF migration startup and adding PHP Apache health routing, .NET build and Compose configuration were revalidated; actual container behavior remains untested.
- No development seed records or privileged users were created.

## Follow-up

Run the corrected Python CI job, start Docker Desktop in an authorized interactive session, use the disposable `smartservicex-dev` Compose project, and test migrations and lifecycle flows there. Record exact test data and results without copying production data.

## Phase 5 recovery follow-up (2026-12-13)

- Full Java Maven suite: 22 passed, 0 failed after JSONB payload mapping correction.
- V4 migration applied on fresh and representative pre-existing disposable PostgreSQL schemas.
- In isolated `smx-phase4`, verified assignment-service downtime/restart recovery, one business assignment, expired worker lease recovery, duplicate delivery, concurrent `SKIP LOCKED` claiming and stale event no-op. Existing PostgreSQL volume preserved.
- Recovery source remains uncommitted pending closure of lifecycle-event and downstream version-guard gaps. Current runner cannot access Docker Engine or authenticated GitHub transport; no fresh Actions result is claimed.

## Version ordering continuation (2026-12-14)

- Java `mvn clean test`: **24 passed, 0 failed, 0 errors, 0 skipped**. This includes unit coverage for event identity/version/idempotency persistence and duplicate worker delivery; it is not PostgreSQL integration coverage.
- .NET explicit test project: **10 discovered, 10 passed, 0 failed, 0 skipped**. .NET service build succeeded with **0 warnings and 0 errors**. Restore used an isolated workspace NuGet config and the existing user package cache. Vulnerability metadata remains unavailable (`NU1900`).
- Frontend lint and production build passed. Playwright discovery found **4 tests**; browser assertions were not run. Python and PHP runtimes are unavailable on PATH.
- Ordering changes add a durable outbox idempotency-key column, a unique complaint/version index, ordered claim SQL, `DESIRED_ASSIGNMENT` and `LIFECYCLE` event types, remove latest-aggregate event discarding, and add .NET version-gap rejection under the serializable mutation transaction.
- PostgreSQL migration/API/concurrency tests were not run: local server requires a password not configured in this execution, and Docker named-pipe access is denied. Do not treat the changes as deploy-ready. See `DISTRIBUTED_RECOVERY.md` for design and limits.

## Final reliability rerun (2026-12-14)

- Java clean test: 24 passed, 0 failed, 0 errors, 0 skipped.
- .NET explicit project: 10 passed, 0 failed, 0 skipped; service build succeeded. NU1900 indicates NuGet vulnerability metadata could not be fetched.
- Python tests in disposable Python 3.12 container: 3 passed, 1 upstream deprecation warning.
- PHP syntax: `config.php`, `index.php`, `reports.php` passed.
- Frontend lint and production build passed. `npm audit --audit-level=high`: 0 vulnerabilities.
- Docker rebuilt all five application images; all six Compose services healthy. Disposable PostgreSQL Flyway history V0–V5 succeeded.
- Playwright: 2 passed, 2 failed (desktop/mobile protected routes pass; registration validation flow fails on both). Failure traces and screenshots saved under `frontend/test-results/`.
- Prior live PostgreSQL/API evidence includes gap blocking then repair, duplicate and stale version behavior, worker restart/lease reclamation, and competing claim lock. Latest admin reassignment reached matching Java/.NET desired state for complaint 5.
- Not verified: close/reassign race, actual worker crash after downstream commit before ack, complete reconciliation, legacy-schema migration/restore, broad role browser workflows. Complaint 1 remains an inconsistent disposable fixture requiring reconciliation investigation.

Release-candidate gate remains blocked; no commit/push/PR.

## Targeted integration recheck (2026-12-14)

- Registration HTTP failure fixed at test-origin configuration; trace verified valid payload and CORS block. Playwright **4/4** passed.
- Stale retry API check: admin requeue of complaint 1 v1 returns 409; Java outbox remains DEAD at attempt 12. Downstream v5 assignment has mismatched department, so no automatic completion was recorded.
- Backup/restore: custom dump restored to a temporary database, retaining expected complaint/outbox counts, Flyway history V0–V5, and .NET migration history; temporary restore resources removed.
- Reassignment/closure concurrency, crash-after-commit worker replay, manual reconciliation, and representative legacy-schema upgrade are still unverified.
- Java 25/25; .NET 10/10; Python 3/3; PHP syntax 3/3; frontend lint/build pass; npm and pip audits report no findings; NuGet advisory check reports no vulnerable packages. Docker Scout sign-in blocks image scanning; Java advisory scan remains open.

## Final integration and database recovery (2026-12-14)

Four API-driven close/reassign race iterations passed: owner close 200, admin reassignment 400, one assignment, Java/.NET CLOSED at the same version, and corresponding events COMPLETED after the worker settled. A Java restart after downstream commit with an expired PROCESSING lease replayed the same command/key and ended with one assignment and completed event.

A PostgreSQL custom-format backup restored into a separate temporary database. Checks confirmed expected complaint/outbox records, Flyway V0–V5, and .NET lifecycle migration history. Existing volumes were preserved; temporary restore resources were removed.

Complaint 1 remains a guarded manual-reconciliation case (Java v1 desired department differs from .NET v5 assignment). Admin retry returns 409 with no state/attempt mutation. Java/.NET race and restart checks were live experiments; repeatable automated database-backed regression harnesses are still required.

## Reconciliation preview continuation (2026-12-14)

Added a unit regression test for the read-only admin preview. It supplies Java v1 ASSIGNED, a DEAD v1 Customer Support event, and a Finance .NET assignment at v5/IN_PROGRESS/REOPENED; the preview returns `CONFLICTING_ASSIGNMENT_DECISION` / `MANUAL_REVIEW_REQUIRED`, fingerprints idempotency keys, and performs no worker or transition calls. This is mocked service evidence only; there is no database-backed repair protocol or API authorization test.

Fresh Java clean suite: **26 passed, 0 failed, 0 errors, 0 skipped** (Surefire XML). .NET explicit project: **10 passed, 0 failed, 0 skipped** with NU1900 advisory-feed warning. Python container: **3 passed** with Starlette deprecation and read-only pytest-cache warnings. PHP syntax: **3/3**. Frontend lint/build passed and npm audit found **0 vulnerabilities**. Six existing `smx-phase5` containers are healthy; they were not rebuilt for this unverified endpoint. V6 was not applied to the retained database.

Complaint 1 was not changed. Durable repair approval/recovery, precondition races, migration V6, and the database-backed integration matrix remain blocked. No commit/push/PR.

## Audited blocked disposition continuation (2026-12-15)

Added a durable reconciliation operation with fixed action `BLOCKED_MANUAL`, requiring a different admin to approve a proposal. The operation records request/approval/execution/cancellation actor IDs and timestamps, versions, assignment metadata, preview and before/after fingerprints, idempotency key, attempts and failure category. Approval/execution re-read the preview; stale state cancels. Execution only records the manual hold and never mutates either business database or supersedes the DEAD event. Operation status and complaint audit history are admin-only; the operation idempotency key is returned as a hash.

Java suite: **34/34** across Surefire reports, including unit cases for approved hold, stale approval/execution cancellation, proposer self-approval rejection, idempotent proposal retry, preview comparison, HTTP 401/403 access guards, and one H2-backed end-to-end Java API flow verifying the blocked disposition and preserved complaint/outbox data. .NET: **10/10**. A new disposable PostgreSQL accepted direct SQL application of V1–V6 and the V6 constraints/indexes. This did not run Flyway or exercise endpoints against PostgreSQL. No complaint 1 operation was created because no administrator approved it; complaint 1 business data remains unchanged.

Still outstanding: repair-capable .NET mutation endpoint (not safe for this evidence), actual PostgreSQL API integration and concurrent approval tests, Flyway runtime validation, service rebuild/live endpoint check, Playwright rerun, and cross-service partial failure/restart matrix. No commits or GitHub actions.

## Verification continuation (2026-12-15)

### Current-source isolated Compose pass (2026-12-15)

`test-cases/phase5_reconciliation_compose_tests.ps1` passed **25 checks, 0 failed** against disposable PostgreSQL and current-source Java/.NET services. The current Compose Python/PHP service images were cached older builds; Python tests mounted current Python source but used dependencies already installed in the image. The check set covered:

- Admin-only preview/proposal and rejection of unauthenticated, USER, and EMPLOYEE access.
- Idempotent proposal; proposer cannot self-approve or replay another admin's approval; terminal reapproval rejected.
- `BLOCKED_MANUAL` execution, duplicate execution, audit actor/timestamps/fingerprint, and unchanged complaint/assignment/DEAD-event state.
- Stale preview rejection at approval and execution; concurrent approvals serialize; approval/cancellation race ends in one valid CANCELLED outcome.
- Manual hold survives Java restart.
- Real lifecycle delivery for assignment, `IN_PROGRESS`, `RESOLVED`, owner closure, owner reopen, and admin reassignment; six durable events completed and exactly one final assignment remained.
- .NET rejects missing initial version, idempotently replays a duplicate command, and rejects a version gap and delayed stale command.

This is not the full requested fault matrix. No automated assertion in this run simulated a lost downstream response after commit, Java crash before acknowledgement, lease expiration/reclaim, concurrent Java worker claims using PostgreSQL `SKIP LOCKED`, or repeated closure/reassignment races. Those remain release blockers and must not be inferred from the live experiments recorded above.

The same test script passed in GitHub Actions run `49401519092`, attempt 2, on the Linux PowerShell Core runner: **25 passed, 0 failed**. This verified the PowerShell Core HTTP-error handling in CI. The run's first attempt found a disposed-response-body problem; the integration helper was updated to use `-SkipHttpErrorCheck` when supported and the subsequent run passed.

This continuation tested the current uncommitted source and preserved all existing Compose volumes. The six existing `smx-phase5` containers remained healthy but still run their earlier images. Docker Hub returned an HTTPS/TLS protocol error for the Eclipse Temurin manifest and the .NET SDK-stage transfer had stalled previously. Current-source Java and .NET test sidecars were built from the locally built Java artifact and .NET publish output over compatible cached runtimes; these sidecars are not the six Compose application containers.

## Final hardening rerun (2026-12-16)

This checkout is `c376b06bd53d5fe3408b9c6d4023907bb6ac127e`, matching the fetched remote branch. Local Java tests passed **40/40** and .NET tests passed **10/10**. GitHub Actions run `49403031242` passed all **7/7** jobs; its disposable Compose job rebuilt services and completed **25/25** PostgreSQL-backed checks. That suite is not the requested distributed failure matrix: manual-hold restart and ordinary duplicate/version cases are covered, while crash-before-ack, lost response, lease reclaim, competing worker claims, and deterministic close/reassign contention are not repeatable tests yet.

Local Docker was unavailable: `com.docker.service` was stopped and `Start-Service` returned “Cannot open com.docker.service service on computer '.'.” The Docker engine pipe was absent. No local Compose services, volumes, migrations, or backups were changed. Fresh V1–V6, V5-to-V6, and V6 restore outcomes remain supported by the earlier disposable run above and were not repeated today.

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

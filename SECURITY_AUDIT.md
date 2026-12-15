# Security audit — Phase 4

Date: 2026-12-13
Scope: source/configuration review plus disposable local runtime checks. This is not a third-party penetration test.

## Verified controls

- Java APIs use JWT authentication and derive roles/ownership from the authenticated database principal. Regression tests cover invalid bearer tokens, role mismatch, and complaint ownership.
- Admin and employee routes are role-guarded; employee assignment updates are checked against linked employee identity. Live requests confirmed an unrelated user received 403 on another user's complaint and an ordinary user received 403 on an admin API.
- Python classification, .NET employee/assignment endpoints, and PHP reporting require the shared internal service token. Disposable runtime requests returned 401 without it and succeeded with it.
- PHP reporting is called by Java's admin-protected reporting route. A live admin report request succeeded.
- Login and password-reset endpoints have in-process throttles. These are not distributed and reset on process restart.
- The default Spring-generated development user has been excluded; JWT is the only enabled interactive authentication mechanism. Basic auth with the previously generated password was denied (401). The Spring Boot 4 exclusion class is `org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration`.
- npm audit found zero current advisories after compatible lockfile updates. No secrets are tracked; local `.env` is ignored.

## Remaining security risks

- Phase 5 adds authenticated profile endpoints and employee availability routes scoped to JWT user/employee identity. Password change verifies the current password and increments token version. Java tests pass 17/17, and live API checks confirm duplicate-email 409 and old-token invalidation.
- Email and password changes require a new login; the profile UI clears local auth and redirects to login. Flyway V3 adding optional phone contact applied successfully on the isolated PostgreSQL 16 development database.

1. Shared internal token is static across services. Configure private networking, TLS, rotation, and separate environments before production.
2. Java rate limits are in-memory per instance, not resilient to restart or horizontal scale. Use an edge/shared limiter for production.
3. Complaint and assignment records live in two services without a durable transactional outbox or reconciliation worker. Idempotent retries improve recovery but cannot guarantee unattended crash recovery.
4. Dependency advisory scans for Java/.NET/Python/PHP could not all be completed: NuGet advisory feed failed TLS authentication and Docker registry requests failed with an HTTP response to HTTPS client. PHP has no Composer lock/manifest. Re-run online audits in CI.
5. Full online dependency advisory coverage remains open. NuGet's service index remains unavailable; Docker registry access now succeeds for the isolated Compose rebuild.

## Dependency scope

- Frontend: `npm audit --audit-level=moderate` — **0 vulnerabilities** after compatible upgrades.
- Java: Maven test resolution succeeded from existing dependencies; no current advisory database scan was available.
- .NET: local tests ran from existing restored outputs; NuGet vulnerability endpoint could not be reached.
- Python: project requirements are pinned; pytest passed in the service image. `pip-audit` was not available offline.
- PHP: syntax checks passed; no Composer dependency manifest is present.

## Deployment requirements

Use unique high-entropy JWT and internal service credentials per environment, TLS on public and private links, a managed secret store, distributed rate limiting, restricted network exposure, database backups, reviewed migrations, and monitoring for assignment/classification failures. Keep database and internal service ports private. Production deployment has not been performed.

## Phase 5 recovery review

Initial outbox V4 implementation provides atomic complaint-creation/event persistence, `SKIP LOCKED` leases, retry/backoff, duplicate-assignment checks, dead-event inspection/retry and a partial reconciliation scan. The complete Java suite is 22/22; disposable migration and isolated Compose recovery scenarios are recorded in `DISTRIBUTED_RECOVERY.md`. Security/reliability review found status transitions are not yet paired with lifecycle events and the downstream assignment write has no expected aggregate-version guard. Therefore stale writes remain possible in a race; treat cross-service recovery as incomplete. Admin replay is admin-role guarded, but operational audit logging for manual replay remains to be added.

## Event ordering review (2026-12-14)

Java owns complaint state and the transactional outbox; .NET owns assignment/employee state. Events carry a UUID, complaint aggregate ID, lifecycle version, event type, and idempotency key. Required lifecycle events are ordered per complaint and are never discarded merely because Java has advanced to a later version. A predecessor in pending, processing, or dead state blocks later claims until retry/recovery. .NET rejects stale versions and gaps atomically with its assignment writes. This is eventual consistency across two local transactions, not a distributed atomic commit. Java acknowledgment updates do not emit reverse events.

Verification is partial: Java tests **24/24**, .NET tests **10/10**, .NET build **0 warnings/errors**, frontend lint/build passed. PostgreSQL-backed sequencing and actual API concurrency/recovery tests were unavailable. Do not treat the outbox as deploy-ready. Python/PHP runtime, Docker, and PostgreSQL credentials are also unavailable; full Playwright assertions were not run.

## Final verification update (2026-12-14)

Current checks: Java 24/24, .NET 10/10, Python 3/3 in disposable container, PHP syntax 3/3, frontend lint/build pass, npm audit high threshold 0 findings, all six isolated Compose services healthy. NuGet vulnerability metadata could not load (NU1900); Java/Python advisory scans were not completed; PHP has no Composer dependency manifest. Playwright is 2/4: protected-route desktop/mobile passed; both registration/login browser cases failed due registration validation. Cross-service recovery is not fully verified; complaint 1's isolated state is inconsistent and its reconciliation remains open. Do not treat Phase 5 as production-ready.

## Targeted advisory and reliability update (2026-12-14)

`pip-audit` found 16 advisories in pytest 8.3.5 and Starlette 0.46.2. Compatible pins were upgraded to FastAPI 0.168.0, Starlette 1.10.0, and pytest 9.0.3; Python tests pass 3/3 and `pip-audit` now reports no known vulnerabilities. NuGet vulnerability audit, run with permission to read the existing user configuration and TLS verification enabled, reports no vulnerable packages. npm audit reports 0 findings. Docker Scout requires a Docker account sign-in; Java advisory scanning remains unverified.

A registration trace showed valid payload values and a browser-level CORS rejection: test origin `127.0.0.1:5173` differed from configured `localhost:5173`. The Playwright origin was corrected; all 4 tests pass. Complaint 1 remains a manual reconciliation case and admin retry is safely blocked with HTTP 409. Cross-service race and worker crash verification remain open.

## Live race and replay checks (2026-12-14)

Live disposable API checks passed four close/reassign iterations and an expired-lease Java restart after downstream commit. The former left one CLOSED assignment at matching Java/.NET versions; the latter replayed idempotently and retained one assignment. The Java retry guard blocks stale v1 over .NET v5 with HTTP 409. This does not resolve complaint 1's mismatch; an audited manual recovery procedure/operation is still needed.

Python advisory scan drove compatible FastAPI 0.168.0, Starlette 1.10.0 and pytest 9.0.3 pins; Python tests and pip-audit pass. NuGet audit with TLS enabled found no vulnerable packages. npm audit found none. Docker Scout sign-in blocks image scanning; Java advisory coverage remains unverified.

### Advisory scan availability

An OSV Scanner source scan for Maven was attempted in a disposable container, but its GHCR image pull failed with a TLS decoding error. Docker Scout is installed but requires account sign-in. No Java or container image advisory result is claimed.

At the preview-only stage, authorization was only statically reviewed and no repair audit workflow existed. The controls added since then are described below.

The API now supports only a fixed `BLOCKED_MANUAL` disposition. Proposal payloads cannot supply status, lifecycle version, employee, or assignment changes. A different authenticated admin must approve; proposal and execution endpoints compare the stored state fingerprint with a fresh cross-service preview. Role tests verify unauthenticated requests receive 401 and a USER receives 403. The operation audit stores admin database IDs and timestamps, not email addresses or raw idempotency keys. This workflow has no downstream writes; it must not be represented as a verified repair. Live endpoint authorization on the rebuilt container and the cross-service repair protocol remain unverified.

## Verification continuation (2026-12-15)

### Current-source checks (2026-12-15)

- npm audit: **0 findings** at `--audit-level=moderate`; this covers the resolved frontend npm dependency tree.
- .NET tests passed **10/10**, but restore emitted NU1900 because `https://api.nuget.org/v3/index.json` was unavailable while fetching vulnerability metadata. No TLS verification was disabled; NuGet advisory coverage is therefore unverified.
- Python tests passed **3/3** from read-only mounted source using the cached image's dependencies; the modified `requirements.txt` was not reinstalled. `pip-audit` is not installed in the available runtime, so neither dependency alignment nor advisory status is verified.
- No Java dependency advisory scanner or Docker image scanner was available in the current environment. Java and container image findings remain unverified; do not describe these stacks as vulnerability-free.
- The test script confirmed every reconciliation API denied anonymous and ordinary USER/EMPLOYEE callers (401/403); a distinct administrator had to approve, and proposer replay was denied. Audit responses expose an idempotency-key fingerprint rather than the raw key. The hold remains `BLOCKED_MANUAL` and does not mutate either business database.
- The Docker Hub SDK/base image pull issue was avoided only for isolated verification by using cached compatible runtime layers and locally produced application artifacts. Standard source Dockerfile base-image supply-chain scanning and full Docker image advisory coverage remain incomplete.

### Advisory scan update (2026-12-15)

`dotnet list package --vulnerable --include-transitive --no-restore` reported no vulnerable packages from the configured NuGet source. The explicit .NET test still emitted NU1900 when it attempted to refresh advisory metadata, so coverage is limited by feed availability. Docker Scout CLI v1.24.0 is installed, but its scan request was rejected by automatic approval review because sending private image metadata to an external service was not authorized. No workaround was attempted; Java and container image advisories remain unverified.

### Final hardening advisory status (2026-12-16)

- `npm audit --audit-level=moderate`: **0 findings**. Resolved direct frontend versions include React/React DOM 19.3.0, React Router 7.18.7, Axios 1.20.0, Vite 8.3.3, ESLint 10.17.0, and Playwright 1.66.0.
- NuGet restore and vulnerability queries for both `dotnet-service` and its test project completed with default TLS verification enabled. Neither project reported vulnerable packages. Resolved production packages: ASP.NET Core OpenAPI 10.0.12, EF Core/Design 10.0.12, Npgsql EF provider 10.0.3, and Swashbuckle 10.2.3. Earlier NU1900 was a feed reachability warning; it cleared after isolated network restore/query.
- Python CI installed the exact pinned requirements and passed **3 tests**. `pip-audit` was unavailable locally, so no fresh Python advisory result is claimed.
- Java dependency advisory scanning remains unavailable. Docker image scanning was not run because the approved external scanner would receive private image metadata; no metadata was transmitted. Keep Java, Python, and image advisory status open.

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

# SmartServiceX Project Audit

Audit date: 2026-12-16
Branch: `phase5-reliability-review`

## Phase 5 final hardening status

At `c376b06bd53d5fe3408b9c6d4023907bb6ac127e`, Java tests pass **40/40**, .NET tests pass **10/10**, and GitHub Actions run `49403031242` passes **7/7 jobs** (including 25 disposable Compose checks, 3 Python tests, and 2 protected-page Playwright tests). Local npm audit reports 0 findings; TLS-verified NuGet advisory queries report no vulnerable packages.

Release blockers remain: the requested distributed crash/lost-response/lease/worker-concurrency matrix is not automated; fresh local Python/pip-audit and database migration/restore runs were unavailable because Docker and Python are absent; Java dependency advisory scanning is outstanding. Keep PR #6 draft. `BLOCKED_MANUAL` is an audited disposition, not a cross-service repair executor. Complaint 1 remains unchanged.

## Architecture found

- React 19 / Vite client with user, employee and admin pages; Axios calls the Java API.
- Java 21 / Spring Boot API owns users, JWT authentication, complaints and workflow orchestration.
- ASP.NET Core assignment service stores employees and assignments through EF Core/PostgreSQL.
- FastAPI classifies complaints with keyword rules.
- PHP reporting reads complaint aggregates directly from PostgreSQL.
- `database/schema.sql` documents a partial shared schema; the Java and .NET services also use ORM schemas.

## Completed features

- Password hashing, JWT login, token versioning and password reset token hashing/expiry are implemented.
- Public registration rejects ADMIN and EMPLOYEE roles.
- Java controllers expose complaint and assignment orchestration; Python classification and .NET auto-assignment clients exist.
- .NET has an initial EF migration, employee/assignment entities and unique employee email index.
- Frontend includes registration, login, reset flow, complaint pages and role-specific dashboards.
- Existing Java tests cover password reset service/controller and application context.

## Confirmed bugs and security issues

1. Complaint assignment and Java complaint state span two services without an outbox/saga. An OPEN complaint remains persisted when assignment is unavailable; same-key retry now retries the assignment. Cross-service recovery still requires operational monitoring/retry.
2. Java and .NET schema histories may differ on legacy installations. Existing Java schemas require careful Flyway baselining; the .NET unique assignment migration requires a zero-duplicate preflight and is not production-applied.
3. Login and reset throttles are in-process memory, so they reset on restart and do not coordinate across instances. Production edge/shared rate limiting is still required.
4. Internal service authentication uses a shared static token and constant-time comparison; private networking, TLS and token rotation remain deployment requirements. This is not mutual TLS.

## Phase 2 work completed

- Java JWT principal includes current user ID, current DB role, and optional linked employee ID. Admin can link an employee record only when the employee email matches the Java account, and DB uniqueness prevents duplicate mapping.
- Employee assignments are exposed through an employee-scoped endpoint; employee status mutations carry the linked employee ID and .NET verifies it against assignment ownership. Admin has manual assignment and global management access.
- Java proxies PHP reporting through an admin-only endpoint; PHP validates a shared internal header. PHP and Python expose health routes.
- Login and password-reset requests are rate-limited in process. These limits are per instance and reset on restart; production multi-instance throttling is still recommended.
- Complaint submit accepts an idempotency key; assignment retry is idempotent, and the workflow validates assignment response before marking the complaint assigned.
- A repeated idempotency key retries automatic assignment if the original complaint was saved OPEN after downstream failure.
- Added pytest classification/input/auth tests and Java invalid-token/role mismatch/ownership regressions. Added CI jobs for PHP syntax and Compose configuration.
- Fixed frontend lint errors through lazy auth initialization, extracted context/hook modules, and cancelable admin dashboard loading.

## Incomplete areas

- PostgreSQL-backed migration validation, complete-stack service integration and successful Playwright end-to-end verification remain outstanding. Docker Desktop cannot start under current Windows service permissions. Playwright configuration, a CI smoke job and route/optional registration tests are now present; local browser execution hung before assertions.
- Python pytest CI initially failed collection because `app` was not on the import path. `python-service/pytest.ini` defines it, and the follow-up GitHub Actions run passed.
- Python/PHP local runtime checks are unavailable; PHP syntax passed in GitHub Actions. No live PHP reporting integration or complete page/API behavior was verified.
- Frontend refresh click and complaint duplicate-submit handling were corrected and lint/build passed, but dashboard/profile/admin management journeys remain incomplete or unverified.
- Java/.NET state synchronization has no durable outbox/saga or worker. Same-key retry is supported, but unattended recovery and cross-service atomicity remain open risks.
- The development Compose stack now applies .NET EF migrations only in `Development`; actual migration application and PHP Apache health routing still need a container run.
- In this environment the PostgreSQL service is running but credentials are not configured for safe local inspection. It was left untouched.

## Implementation priorities

| Priority | Remaining work |
| --- | --- |
| P0 | Add durable cross-service recovery/status reconciliation and shared rate limiting before horizontal production scale. |
| P1 | Validate Flyway/EF migration apply and rollback on disposable PostgreSQL; check unique assignment constraints against existing rows. |
| P1 | Run Compose services and full API integration in an authorized Docker-enabled environment; test assignment failure/retry and lifecycle synchronization. |
| P1 | Verify Python pytest CI after the import-path correction; add .NET tests and Playwright workflows. |
| P2 | Complete profile, employee availability, admin management, report, responsive and error-state frontend review through live workflows. |

## Verification notes

## Phase 5 source changes (not yet runtime verified)

- Java source now provides `/api/users/me` profile read/update and `/api/users/me/password`; updates derive user ID from the JWT principal, never accept a role, protect duplicate email, verify current password, and revoke existing tokens by incrementing `token_version`. These endpoints remain uncompiled/unverified in Phase 5.
- User profiles now include optional `phone_number` through additive Flyway migration V3. Existing schema rows are preserved.
- Java source adds employee-self endpoints that proxy linked employee profile and availability through the internal token. The employee ID comes from the current principal. The .NET availability operation refuses to mark an employee available while active assignments exist; automatic selection already filters to available employees under row lock.
- Responsive profile and employee availability UI is implemented. Java tests pass 17/17, Flyway V3 applied on PostgreSQL 16.15, profile API lifecycle checks pass, frontend lint/build pass, and desktop/mobile protected-route checks pass. Employee-linked availability remains to be live-tested with a linked employee identity.
- Transactional outbox/reconciliation, expanded admin filters, full browser workflows, online dependency scans and running Java container auth verification remain open.

## Phase 4 revalidation (2026-12-13)

The historical limitations below reflect earlier sessions. In Phase 4 Docker became available under authorized execution. All six isolated Compose services reported healthy; disposable PostgreSQL accepted EF and Flyway migrations and a fresh Java-only schema was also migrated. The duplicate-assignment query returned zero rows. Live service calls verified internal token enforcement, the complaint lifecycle, status synchronization, idempotent creation, authorization denials, reassignment, and Java-to-PHP reporting. See `DATABASE_MIGRATION_REPORT.md` and `INTEGRATION_TEST_REPORT.md` for detail.

Current test results: Java 14/14; .NET transition policy 9/9; Python 3/3 in the Python container; PHP syntax checks for three files; frontend lint/build pass; npm audit zero vulnerabilities. Playwright remains blocked by a local browser process hang before assertions. Docker image rebuild after the latest auth config change is blocked by Docker Hub metadata TLS/protocol error. NuGet vulnerability service access fails TLS authentication.

Java Basic/form login is disabled and the Spring Boot 4 generated fallback user is excluded. Java unit tests pass and generated password output no longer appears in test logs. The currently running Java container was built before that last edit, so post-edit runtime validation still awaits a successful Docker image build.

Remaining high-priority gaps are durable cross-service outbox/reconciliation, self-service employee availability and profile management integration, full admin provisioning/profile UI, browser E2E across all three roles, shared/distributed rate limiting, and dependency advisory scans from an online-capable environment. Phase 4 did not modify or query any production database.

## Historical verification notes

Java tests: 14 passed including ownership and close synchronization. .NET latest build succeeded with zero warnings/errors and transition-policy tests passed 9/9. Frontend lint and production build succeeded after admin assignment/complaint lifecycle UI changes. Playwright discovery lists four desktop/mobile route and optional registration tests, but local browser execution hung before assertions. Python/PHP runtimes are unavailable locally; their GitHub Actions jobs passed after pytest import configuration. Compose syntax passes with temporary values, but Docker daemon is unavailable; no image/service/integration tests ran. The installed PostgreSQL service was left untouched because credentials were not configured; an earlier disposable server startup was blocked by sandbox token restrictions. The assignment uniqueness migration must be checked against duplicate assignments before production. Existing Java installations need an operator-reviewed Flyway baseline after schema comparison. In-memory rate limits are not shared across instances. Internal shared-token protection depends on private networking and token rotation; shared static tokens are not mutual TLS.

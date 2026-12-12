# SmartServiceX Project Audit

Audit date: 2026-12-13
Branch: `security-hardening`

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

- PostgreSQL-backed migration validation, complete-stack service integration and Playwright end-to-end verification remain outstanding because the local PostgreSQL server and Docker daemon could not start in this environment.
- PHP report integration and all page/API behavior need live configuration to verify; Python and PHP syntax/tests could not run because local runtimes are unavailable.
- No PR was prepared because user prohibited pushing and no remote operation was authorized.

## Implementation priorities

| Priority | Work |
| --- | --- |
| P0 | Bind Java authorization to database identity; protect ownership, admin and employee operations; remove development JWT secret fallback. |
| P0 | Authenticate internal service traffic and close direct .NET access. |
| P1 | Make assignment atomic/idempotent; enforce legal transitions and align complaint/assignment states. |
| P1 | Add safe PostgreSQL migration configuration without destructive data changes. |
| P1 | Add Compose, CI, environment templates and targeted tests. |
| P2 | Verify all pages and APIs in a configured runtime; update user/deployment docs and test cases. |

## Verification notes

Java tests: 12 passed. .NET latest build succeeded with zero warnings/errors. Frontend lint and production build succeeded. Python/PHP runtimes are unavailable. Compose syntax passes with temporary values, but Docker daemon is unavailable; no image/service/integration/E2E tests ran. A disposable PostgreSQL cluster initialized but server launch was blocked by the Windows sandbox token error, so migrations were not applied. The assignment uniqueness migration must be checked against existing duplicate assignments before production. Existing Java installations need an operator-reviewed Flyway baseline after schema inventory. In-memory rate limits are not shared across instances. Internal shared-token protection depends on private networking and token rotation; shared static tokens are not mutual TLS. Manual hosted-service configuration and a GitHub push require credentials/configuration.

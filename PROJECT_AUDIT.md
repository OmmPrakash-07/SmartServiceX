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

1. Complaint creation accepts `userId` from the URL and does not bind it to the authenticated principal.
2. Complaint/user details and user complaint lists permit cross-account IDOR. Complaint status updates and deletion lack role/ownership checks; arbitrary status changes are accepted.
3. Assignment status updates accept any authenticated user. Assignment reads and write operations in .NET are unauthenticated, including direct auto-assignment and employee administration.
4. Java JWT secret has a known development fallback. JWT filter treats invalid bearer tokens as anonymous and trusts the role claim instead of the current database role.
5. Java create-complaint transaction can persist the complaint then fail assignment without a retry/reconciliation mechanism; successful assignments do not mark complaint ASSIGNED. Reopening is not implemented as a coordinated reassignment flow.
6. .NET auto-assignment checks for existing assignment, selects an employee and saves without transaction/locking or database uniqueness, allowing duplicate complaint assignment and double allocation under concurrency. `CLOSED` is treated inconsistently as an active assignment by the duplicate check.
7. .NET assignment status updates allow invalid state transitions and can mark an employee available while another active assignment exists.
8. Spring Hibernate `ddl-auto=update` is enabled; no safe, versioned Java schema migration tool/configuration is present. Existing SQL schema does not fully represent current Java entities and shared service tables.
9. CORS allows credentials with a configured origin and localhost; .NET APIs are public despite narrow CORS (CORS is not authorization). PHP reporting endpoint has no authentication and exposes aggregate complaint data to any caller.
10. Internal Java-to-.NET/Python calls have no service authentication. Direct network exposure therefore allows service impersonation/abuse.

## Incomplete areas

- Deployment and CI workflows, root Docker Compose, root safe environment template, and comprehensive tests are absent.
- Complaint reassignment/reopen behavior and reliable status synchronization are not implemented end to end.
- PHP report integration and page/API behavior need live configuration to verify.
- Frontend pages can be inspected statically, but browser-based end-to-end behavior requires running services and database.
- No PR can be prepared without pushing branch and repository host access.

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

Java tests: 9 passed. .NET build succeeded with zero warnings/errors. Frontend production build succeeded; lint reports three existing violations in `AuthContext.jsx` and `AdminDashboard.jsx`. Python compile check is blocked because Python is not installed/on PATH. `docker compose config --quiet` passed with temporary validation env values (Docker user config warning); containers were not started. Browser E2E was not run. Java authorization hardening and internal shared-token checks are implemented in the working branch, with .NET assignment locking and additive migrations. The assignment uniqueness migration must be checked against existing duplicate assignments before production migration. Java Flyway on existing installations needs an operator-reviewed baseline at version 1 after schema comparison. Manual hosted-service configuration and a GitHub push are outside this workspace and require credentials/configuration.

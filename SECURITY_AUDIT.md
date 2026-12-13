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

# Phase 4 report

Date: 2026-12-13
Branch: `security-hardening`

## Completed and verified

- Inspected repository instructions, audit/checklist, branch and origin. Remote fetch completed earlier in this phase; no force push or merge was used.
- Created an isolated Compose project `smx-phase4`; Docker reports all six services healthy: PostgreSQL, Java, ASP.NET Core, FastAPI, PHP reporting, and frontend. Existing unrelated containers and volumes were left alone.
- Added frontend image, Nginx SPA fallback/health response, and build-context ignores. Added the Spring Boot Flyway starter that the Java service needed to run Flyway under the current Boot version. Compose sets Flyway baseline version 0 only for its shared development schema.
- Applied .NET EF migrations and Java Flyway migrations on the disposable PostgreSQL database. Also applied Java migrations to a separate empty disposable database. The duplicate-assignment query returned zero rows and expected unique indexes were present.
- Exercised live APIs using only disposable test accounts/database: registration and login; classification through FastAPI; Java complaint persistence; .NET automatic assignment; employee acceptance/resolution; Java status synchronization; owner close and reopen; admin reassignment; repeated idempotency key; ownership/admin authorization denials; and PHP report proxy.
- Compatible frontend dependency updates completed. Current `npm audit` reports zero vulnerabilities. Frontend lint and Vite production build pass.
- Java 14/14 tests, .NET transition-policy 9/9, Python 3/3 tests, PHP syntax on three files, frontend lint/build pass.
- Removed unused HTTP Basic/form login and Boot's generated fallback user from Java configuration. Before the change, the logged generated password could not authenticate a protected endpoint (401); the fallback is now excluded and not configured. Open Session in View is disabled.
- Rewrote README and added the reports linked from TASKS.md. CI now includes frontend npm audit and builds all Compose images.

## Not verified or still incomplete

- A local Playwright run started browsers/workers but hung before assertions or test results; the process was stopped. No complete UI E2E claim is made.
- Docker image rebuild after the Java auth change failed during Docker Hub metadata fetch: `http: server gave HTTP response to HTTPS client`. Thus the currently running healthy Java image predates that latest auth configuration edit. Java unit tests compiled and passed locally, but latest runtime behavior awaits a successful rebuild/restart.
- Java's Maven test run passes using a workspace-local Maven repository. .NET tests pass using existing restored build outputs and a workspace-local CLI home; NuGet vulnerability service fetch failed TLS authentication. Host Python/PHP were unavailable, so Python and PHP were checked inside running containers.
- CI Actions could not be queried because `gh` is not authenticated in this session. The pushed workflow result remains pending.
- Browser-backed user/profile, employee availability, admin management, and responsive flows need implementation/verification. Employee availability API exists only behind the internal service and is not yet exposed as an employee self-service frontend operation.
- Cross-service status changes still have no durable transactional outbox/reconciliation worker. Idempotency and repeat-request recovery exist, but crash recovery is not guaranteed.
- Shared internal token rotation/TLS and distributed rate limiting require production configuration.

## Git status

Phase 4 changes were committed as `b8cad42d2f2b11fb8b5861837e8501794ee81243` and pushed to `origin/security-hardening`; `git ls-remote` confirmed the same SHA. The pre-existing empty `python-service/tests/__init__.py` remains untracked and was intentionally not staged. Local `.env` is ignored and was not committed.

GitHub Actions run `49035792459` for `b8cad42` completed successfully: all seven jobs passed, including Java tests, .NET build/tests, Python tests, PHP syntax checks, frontend npm audit/lint/build, Compose image builds, and the protected-route Playwright smoke. A follow-up docs-only commit also triggered a CI run; its result is checked separately.

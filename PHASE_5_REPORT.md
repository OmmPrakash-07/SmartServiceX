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

## Git and CI

This report will be updated with the commit, push, and CI run after the verified slice is committed.

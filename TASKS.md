# Development Checklist

## Audit

- [x] Map repository architecture and existing features.
- [x] Record confirmed defects, risks and priorities in `PROJECT_AUDIT.md`.
- [x] Create development branch `security-hardening`.

## P0 Security

- [x] Derive user identity from authenticated database principal; enforce ownership/admin/employee authorization on Java APIs.
- [x] Require strong non-default JWT signing key.
- [x] Authenticate internal service calls to Python, .NET and PHP reporting (shared secret token).
- [ ] Protect PHP reporting endpoint.

## P1 Workflow and data

- [x] Add PostgreSQL-locked .NET auto-assignment and unique complaint assignment index.
- [ ] Make manual assignment atomic; define complaint/assignment transitions including reopen and reassignment.
- [ ] Define complaint/assignment transitions including reopen and reassignment.
- [ ] Add safe PostgreSQL migration setup, preserving existing data.

## Delivery and verification

- [x] Add root Docker Compose and safe `.env.example`.
- [x] Add additive Java Flyway schema and .NET uniqueness migration configuration.
- [ ] Add unit, integration and end-to-end coverage (existing Java tests pass; security/workflow/browser tests remain).
- [x] Add GitHub Actions CI.
- [x] Run available builds, lint and tests and record results (results below).
- [x] Update README, `TEST_CASES.md`, and production deployment documentation.
- [ ] Prepare a pull request when remote access is available.

## Verification results

- Java `mvn test`: **9 tests passed** after adding an isolated H2 test database.
- .NET `dotnet build --no-restore`: **succeeded**, 0 warnings, 0 errors.
- Frontend `npm run build`: **succeeded**.
- Frontend `npm run lint`: **failed** on three existing hook/fast-refresh violations in `AuthContext.jsx` and `AdminDashboard.jsx`.
- Python compile check: unavailable because neither `python` nor `py` is installed/on PATH.
- Java Flyway migration: test suite passed with new dependencies; production migration baseline is manual and documented.
- Docker Compose and browser E2E: not run; Docker availability/runtime configuration and E2E harness are not yet confirmed.
- `docker compose config --quiet`: succeeded with temporary non-secret validation values; Docker emitted a warning that its user config file is inaccessible, and no containers/images were started.

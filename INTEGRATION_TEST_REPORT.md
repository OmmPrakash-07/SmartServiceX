# Integration test report

Date: 2026-12-13
Branch: `security-hardening`

## Verified locally

- Java Maven unit/application tests: 12 passed, 0 failures/errors.
- .NET assignment service: build passed, 0 warnings/errors.
- Frontend ESLint and Vite production build passed.
- Docker Compose configuration parsed successfully using temporary, non-production values.
- GitHub Actions for commit `0c675b2` passed PHP syntax, Compose validation, Java, .NET, and frontend jobs.

## GitHub CI failure and follow-up

The Python job on commit `0c675b2` failed during pytest collection because `app` was not on pytest's import path. `python-service/pytest.ini` now sets the project root as `pythonpath`; the correction is pending a follow-up push and CI run. The tests have not been locally run because Python is unavailable on this machine.

## Not verified

- Docker Desktop service is installed but stopped. Starting the desktop application did not bring up the daemon; starting `com.docker.service` failed with Windows `Cannot open com.docker.service` access error.
- The PostgreSQL Windows service is running, but read-only database listing requires credentials that are not configured in this environment. It was not used. No local or production database was modified.
- Python and PHP are not installed/on PATH. PHP syntax was checked by the successful GitHub Actions run; Python pytest awaits corrected CI.
- Container image builds, service-to-service requests, live API flows, migration apply/rollback, duplicate-record preflight, Playwright workflows, and mobile/desktop browser behavior were not executed.
- No development seed records or privileged users were created.

## Follow-up

Run the corrected Python CI job, start Docker Desktop in an authorized interactive session, use the disposable `smartservicex-dev` Compose project, and test migrations and lifecycle flows there. Record exact test data and results without copying production data.

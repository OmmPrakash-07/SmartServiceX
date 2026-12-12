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

- Docker Desktop service is installed but stopped. Starting the desktop application did not bring up the daemon; starting `com.docker.service` failed with Windows `Cannot open com.docker.service` access error.
- The PostgreSQL Windows service is running, but read-only database listing requires credentials that are not configured in this environment. It was not used. No local or production database was modified.
- Python and PHP are not installed/on PATH. PHP syntax and Python pytest passed on GitHub Actions.
- Container image builds, service-to-service requests, live API flows, migration apply/rollback, duplicate-record preflight, Playwright workflows, and mobile/desktop browser behavior were not executed.
- Local Playwright cannot currently complete browser assertions; its protected-route smoke passed in GitHub Actions. The E2E registration/login spec also requires a separate disposable backend URL and was not executed.
- After enabling development-only EF migration startup and adding PHP Apache health routing, .NET build and Compose configuration were revalidated; actual container behavior remains untested.
- No development seed records or privileged users were created.

## Follow-up

Run the corrected Python CI job, start Docker Desktop in an authorized interactive session, use the disposable `smartservicex-dev` Compose project, and test migrations and lifecycle flows there. Record exact test data and results without copying production data.

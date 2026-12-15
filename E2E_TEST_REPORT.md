# E2E test report

Date: 2026-12-13
Environment: disposable Compose project `smx-phase4` with an isolated PostgreSQL volume.

## Browser test status

Playwright is configured for desktop Chromium and Pixel 7 emulation. Existing browser specs cover anonymous protected-route redirects and registration/login when an isolated API URL is supplied. A local attempt against the running frontend started the test runner but hung before any assertion/result output; it was interrupted. GitHub Actions runs `49035792459` and `49035987026` passed the existing protected-route smoke job. Registration/login and the multi-role browser lifecycle are not covered by the current CI browser suite.

## API-backed lifecycle verification

Using disposable accounts and the live Compose services, the following real HTTP operations completed:

1. Register and log in a user.
2. Submit a complaint; FastAPI classification returned category/priority and Java persisted it.
3. .NET automatically assigned an available employee.
4. Linked employee loaded assignments, accepted the complaint, and submitted resolution.
5. Owner closed and reopened it; assignment status synchronized.
6. Admin reassigned to a second employee; the new employee saw the assignment.
7. Same idempotency key returned the existing complaint; unauthorized owner/admin access was denied.
8. Admin report request traversed Java to PHP successfully.

This is API-level integration verification, not browser E2E. Employee/admin/profile UI, browser screenshots, responsive layout assertions, and invalid-transition UI flows remain unverified.

## Current browser blocker

Playwright worker process did not produce assertion output in this Windows runtime despite local Chromium binaries. GitHub Actions did pass the protected-route smoke in both Phase 4 runs. Browser traces and screenshots were not produced locally because the runner did not reach a reported test failure.

## Phase 5 recheck

On 2026-12-13, the browser cache was found at `frontend/.playwright-browsers`; standalone Chromium launches and both protected-route projects pass using it. Playwright config now sets this workspace cache by default. The route smoke asserts desktop and mobile redirects. The test takes 12–17 seconds per project in this Windows environment and teardown remains slow. Authenticated role workflows remain outstanding.

## Confirmed CI path mismatch and hotfix

Run `49092406899`, job `151011690936` (`frontend-e2e`), failed before assertions because CI installed Chromium in Playwright's default Linux cache while configuration forced test execution to `frontend/.playwright-browsers`. The separate `fix/playwright-ci-browser-path` hotfix aligns install and test paths with a job-level `PLAYWRIGHT_BROWSERS_PATH`, preserves external overrides and Windows workspace-local support, and uploads test results/reports on failure. Local lint/build and focused desktop/mobile protected-page checks passed. GitHub Actions results and PR creation could not be verified from the current credential context. Compare URL: https://github.com/OmmPrakash-07/SmartServiceX/compare/main...fix/playwright-ci-browser-path?expand=1

## Final browser rerun (2026-12-14)

Using the rebuilt application and installed workspace Chromium, desktop and mobile protected-route tests pass. The full run was **2 passed, 2 failed**. Both registration/login cases reached the register form and submitted but stayed on `/register` with a validation error; screenshots and traces are retained in `frontend/test-results/`. The failure is real and was not skipped or weakened. The registration fields now have associated labels and autocomplete metadata; that accessibility fix resolved the original locator setup issue but did not resolve the API validation failure. Authenticated user/employee/admin journeys remain unverified.

## CORS regression fix (2026-12-14)

The saved browser trace showed the actual `POST /api/users` request with valid keys (`name`, `email`, `password`, `role: USER`) and unique email. There was no HTTP response (`net::ERR_FAILED`): Playwright opened the UI on `127.0.0.1:5173`, but Java's exact CORS allowlist used `localhost:5173`. Preflight from localhost returned 200; preflight from 127.0.0.1 returned 403. Playwright's default URL is now localhost and the test asserts POST status 201. Desktop and mobile registration/login passed independently; full suite passed **4/4**. Four random E2E accounts were removed from the disposable database.

## Final browser verification (2026-12-14)

After aligning Playwright's default origin to `http://localhost:5173`, independent desktop and mobile registration/login runs passed, and a final full run passed **4/4** (protected redirects plus registration/login on both projects). Registration status is asserted as HTTP 201. UUID-scoped temporary accounts were deleted from the disposable database after the test. The prior CORS diagnosis remains: API allowlisted localhost and rejected 127.0.0.1.

## Latest browser verification (2026-12-15)

The latest serial desktop/mobile run against `http://localhost:18080/api` passed **4/4**: protected-page redirect and registration/login on desktop Chromium and mobile Chromium. The registration test exercised the isolated current-source Java service. Frontend lint/build also passed after removing the generated Docker staging directory from the lint workspace; npm audit reported 0 findings at the moderate threshold.

The PR's latest GitHub Actions run `49401519092`, attempt 2, also passed the `frontend-e2e` job on Linux. The PR remains draft for distributed reliability and security gaps outside browser coverage.

The four existing desktop and mobile Chromium cases passed serially against the isolated current-source Java API (`E2E_API_BASE_URL=http://localhost:18081/api`): protected-route redirects and registration/login assertions, **4 passed**. The first parallel attempt timed out during Playwright page setup before assertions; rerunning with one worker executed all assertions successfully. Trace artifacts from the failed setup remain under `frontend/test-results/` as diagnostics.

## Final hardening CI (2026-12-16)

On commit `c376b06bd53d5fe3408b9c6d4023907bb6ac127e`, Actions run `49403031242` passed the `frontend-e2e` job. Its configured scope is `--grep "protected pages"`: **2 passed** across desktop/mobile, not the full 4-case authenticated registration/login suite. The earlier full desktop/mobile suite remains **4/4 passed** as recorded above. A local protected-pages rerun also completed both assertions, but Playwright hung during teardown and was stopped without a successful process exit. Local Docker was unavailable for a new isolated service-backed E2E run.

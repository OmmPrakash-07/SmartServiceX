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

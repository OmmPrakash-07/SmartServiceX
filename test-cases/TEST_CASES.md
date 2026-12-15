
## Security regression cases

| ID | Scenario | Expected result |
| --- | --- | --- |
| SEC-01 | Request Java API with missing/invalid bearer token | Protected endpoints return 401 |
| SEC-02 | USER creates a complaint while providing another user's ID | Request body/URL cannot select owner; authenticated account owns the complaint |
| SEC-03 | USER reads or lists another user's complaint | 403; own complaint remains readable |
| SEC-04 | USER changes/deletes a complaint status | 403 |
| SEC-05 | EMPLOYEE updates assignment status through Java gateway | Authorized employee/admin only; valid transition synchronizes complaint state |
| SEC-06 | Call .NET or classifier without internal token | 401 |
| SEC-07 | Concurrently auto-assign the same complaint or employee | At most one assignment succeeds; no employee receives concurrent active assignments |
| SEC-08 | Start Java without JWT_SECRET | Startup fails rather than using a built-in signing secret |
| SEC-09 | Request a protected Java route using the former generated Basic credential | 401; Boot's generated fallback user is not configured |
| SEC-10 | Edit `/api/users/me` with a forged role or another user ID | Only the current principal's permitted profile fields change |
| SEC-11 | Change password with an incorrect current password | Request rejected; password and token version remain unchanged |
| SEC-12 | Change email to another account's address | 409; no profile change |
| SEC-13 | Employee availability update references another employee | No employee ID is accepted; current linked employee only |
| SEC-14 | Employee requests available while active assignment exists | 409; active work must finish first |

## Workflow cases

| ID | Scenario | Expected result |
| --- | --- | --- |
| WF-01 | Create complaint with classifier and available employee | Complaint classification saved; assignment created; complaint becomes ASSIGNED — verified through disposable live APIs |
| WF-02 | Employee starts then completes work | Assignment IN_PROGRESS/COMPLETED and complaint IN_PROGRESS/RESOLVED — verified through disposable live APIs |
| WF-03 | Owner requests reopen after resolution | Complaint and assignment are reopened consistently — verified through disposable live APIs |
| WF-04 | No employee is available | Complaint remains visible with retryable/unassigned outcome — not exercised in Phase 4 |
| UI-01 | Exercise each route, form, action and API error state in browser | No dead controls; errors and loading states are visible |
| UI-02 | Refresh the Admin Dashboard | Requests complete with an AbortSignal or without cancellation; click events are not treated as request signals |
| WF-05 | Rapidly submit the same complaint form | Duplicate clicks are blocked and the request uses one idempotency key |
| WF-06 | Owner closes a resolved complaint | .NET assignment becomes CLOSED and Java complaint becomes CLOSED — verified through disposable live APIs |
| UI-03 | Owner accepts or rejects a resolution | Close and reopen actions show progress, outcome and API errors |
| UI-04 | Admin manages complaints and assignments | Admin list shows all complaints; open/reopened complaint can be manually assigned or reassigned to an available employee — API reassignment verified; browser flow unverified |

## Current executable regression coverage

- Java: `JwtAuthenticationFilterTest` rejects invalid JWTs and token roles that no longer match the database; `ComplaintOwnershipTest` rejects cross-user complaint reads.
- Python: `python-service/tests/test_classifier.py` checks classification, missing internal token and validation failures. Run with `pytest` from `python-service` after installing `requirements.txt`.
- Java profile/security regression suite: 17 tests pass; .NET suite: 10 tests pass; Python: 3 tests pass in the service container; PHP syntax passes in CI; npm audit previously reported zero advisories; frontend lint/build pass.
- Live profile API and anonymous protected-route browser checks pass. Full authenticated role journeys, employee-linked availability, UI-03 and UI-04 remain unverified. See [E2E_TEST_REPORT.md](../E2E_TEST_REPORT.md).

## Phase 5 distributed recovery regressions

| ID | Scenario | Expected/result |
| --- | --- | --- |
| REC-01 | Assignment service is down during complaint creation | Complaint and matching outbox event commit atomically; verified in isolated Compose. |
| REC-02 | Assignment service returns after downtime | Worker retries and creates one assignment; verified. |
| REC-03 | Worker lease expires after restart | Event is reclaimed and completed idempotently; verified. |
| REC-04 | Concurrent workers contend for one event | PostgreSQL `SKIP LOCKED` prevents duplicate claim; verified with concurrent transactions. |
| REC-05 | Stale event is delivered after complaint version advances | Event is marked superseded without a new assignment; verified, although the current downstream pre-check has a race and is not a complete version guard. |
| REC-06 | Close/reopen/reassignment concurrent with outbox write | Must persist matching versioned event and reject stale downstream mutation; not implemented/verified. |

## Added regression cases (2026-12-14)

- Browser registration posts valid `name`, `email`, `password`, and `role: USER` fields; asserts HTTP 201 and login success with UUID email. Use the CORS-allowed configured `localhost` origin. Desktop/mobile full run currently passes 4/4.
- Stale outbox retry must return HTTP 409 when downstream lifecycle version is newer; preserve DEAD status and attempts. Complaint 1 currently requires manual reconciliation because assigned department differs.
- Backup/restore verification checks row counts plus Flyway and EF migration histories in a separate disposable DB.
- Pending integration cases: repeated reassignment/closure race, true worker crash after downstream commit before ack, audited manual reconciliation, and representative legacy-schema migration.

## Final live integration results (2026-12-14)

Four database-backed API race iterations: closure HTTP 200, concurrent reassign HTTP 400, one assignment, final CLOSED at matching Java/.NET version, all events complete. Worker crash-window simulation: .NET command committed, Java stopped before outbox acknowledgment, expired lease reclaimed after restart, duplicate command/key replayed idempotently, exactly one assignment.

Stale complaint 1 test: downstream v5 assignment differs from Java's v1 desired department; retry returns 409 and retains DEAD event unchanged for manual recovery. Backup/restore of disposable PostgreSQL verified row and migration histories. Full automated database race/recovery harness, controlled manual reconcile operation, and representative legacy migration remain outstanding.

- Reconciliation preview unit case: show Java and .NET snapshots plus all event statuses; hash keys; classify complaint 1 as `CONFLICTING_ASSIGNMENT_DECISION` / `MANUAL_REVIEW_REQUIRED`; assert no mutation. Passed locally. API authorization, preview-to-approval concurrency, durable operation recovery, and cross-database state assertions remain pending.

- BLOCKED_MANUAL operation cases: repeatable second-admin approval/execution disposition, stale fingerprint cancellation, and proposer self-approval rejection are covered at Java service level. MockMvc now rejects unauthenticated (401) and ordinary-user (403) preview/proposal requests. These do not replace real PostgreSQL persistence or Java/.NET boundary tests.
- Additive V6 SQL was applied directly in order after V1–V5 on a disposable PostgreSQL instance; operation constraints and indexes were present. Flyway history, existing volume upgrade, and restore including V6 remain unverified.

## Verification continuation (2026-12-15)

### Repeatable isolated Compose regression (2026-12-15)

Added `phase5_reconciliation_compose_tests.ps1`; latest run passed **25 checks, 0 failed** against disposable PostgreSQL and current-source Java/.NET services. Coverage includes role authorization, dual-admin approval, proposer denial, duplicate proposal/execution, stale preview and execution, concurrent approval and cancellation, hold persistence after Java restart, end-to-end assignment/progress/resolve/close/reopen/reassign, one final assignment, six completed lifecycle events, and .NET duplicate/gap/delayed-stale version behavior.

The run found and closed a lifecycle regression: authenticated `RESOLVED` from `IN_PROGRESS` had no matching service transition case. A unit regression now verifies durable lifecycle outbox creation for that transition.

GitHub Actions run `49401519092`, attempt 2, passed the same PostgreSQL-backed script on PowerShell Core with **25/25** checks. The final CI run's Docker Compose, backend, assignment-service, frontend, Playwright, Python, and PHP jobs all passed.

Still needed for repeatable reliability coverage: downstream commit with lost response, Java crash before acknowledgement, worker lease expiry/reclamation, concurrent PostgreSQL `SKIP LOCKED` worker claims, and deterministic reassignment/closure race. Do not count prior live experiments as automated tests.

### Final hardening coverage status (2026-12-16)

Latest commit `c376b06bd53d5fe3408b9c6d4023907bb6ac127e` passed Actions run `49403031242` (**7/7 jobs**). Docker Compose rebuilt the services and ran the existing **25 checks**. Existing checks cover `BLOCKED_MANUAL` durability after Java restart, .NET duplicate idempotency, version-gap/stale-command rejection, and normal lifecycle synchronization. They do not satisfy these distributed failure cases as repeatable tests:

| Scenario | Automated status |
| --- | --- |
| .NET commits, response is lost before Java acknowledgement | Not covered |
| Java worker crashes before acknowledging committed command | Not covered |
| Java restarts and replays the same command idempotently | Previously exercised manually; not repeatable in suite |
| Expired worker lease is reclaimed | Not covered |
| Multiple workers contend on PostgreSQL `SKIP LOCKED` | Not covered |
| Duplicate outbox event with the same idempotency key | .NET duplicate command covered; Java outbox duplicate delivery not covered |
| Out-of-order lifecycle versions | .NET gap and delayed stale command covered; Java event-order race not covered |
| Admin reassignment races complaint closure | Previously exercised manually; no deterministic automated barrier |
| Concurrent updates preserve assignment uniqueness | Sequential final count and DB constraint checked; concurrent race not covered |
| Manual hold survives service restart | Covered by Compose check |

New cases must assert Java and .NET state, lifecycle version, assignment count, event status, and audit records against disposable PostgreSQL before release readiness can be reconsidered.

This continuation tested the current uncommitted source and preserved all existing Compose volumes. The six existing `smx-phase5` containers remained healthy but still run their earlier images. Docker Hub returned an HTTPS/TLS protocol error for the Eclipse Temurin manifest and the .NET SDK-stage transfer had stalled previously. Current-source Java and .NET test sidecars were built from the locally built Java artifact and .NET publish output over compatible cached runtimes; these sidecars are not the six Compose application containers.

- Java clean suite: **35 passed, 0 failed, 0 errors, 0 skipped** (11 Surefire suites).
- .NET explicit test project: **10 passed, 0 failed**. Build succeeded; NU1900 reports the NuGet vulnerability feed could not be reached. TLS verification was not disabled.
- Python: **3 passed** in a disposable container with the source mounted read-only.
- PHP: **3/3 syntax checks passed**.
- Frontend: lint and production build passed; npm audit reported **0 vulnerabilities** at the selected threshold.
- Playwright: **4/4 passed** serially on desktop and mobile against the isolated current-source Java service. An initial parallel run timed out while setting up Chromium pages; serial execution allowed the browser assertions to run.
- Flyway: a real Java startup applied V1–V6 on an empty disposable PostgreSQL database and validated the schema with Hibernate. A database migrated through V5 was then upgraded by startup to V6. The reconciliation indexes and `VARCHAR(64)` fingerprint columns were checked. A V6 custom-format backup restored into a new disposable database; restored schema history ended at V6 with the expected reconciliation and outbox rows.
- Live manual-hold API: unauthenticated access returned 401; USER and EMPLOYEE access returned 403. An admin proposal was idempotent; self-approval was rejected; a distinct admin approved. Execution returned `BLOCKED_MANUAL`, repeated execution was safe, and terminal re-approval returned 409. A stale preview and a state change between approval and execution each caused cancellation with an auditable reason. The operation survived Java restart. In the disposable fixture, complaint business state remained `OPEN:1` and its source event remained `DEAD`.

The hold is a safe disposition and audit record, not a cross-service repair. Complaint 1 in the existing `smx-phase5` database was not changed. It remains a manual-review case; missing history was not fabricated, the downstream version was not decremented, and the DEAD event was retained.

Not verified in this continuation: repeatable database-backed concurrent-approval tests, the full distributed race/crash/reconciliation matrix, rebuilding/recreating all six Compose services from current source, Docker image advisory scanning, and a successful Java dependency advisory feed scan. The six existing containers being healthy does not establish source/image alignment. Java and container advisories remain unverified; NuGet advisory metadata is unavailable. The worktree remains uncommitted and unpushed; no CI run or PR exists. **Phase 5 is not release-ready.**

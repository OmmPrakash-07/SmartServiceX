# Distributed recovery status

Date: 2026-12-13

## Versioned ordering update (2026-12-14)

The current working-tree design treats Java as the owner of complaint lifecycle state and .NET as the owner of assignment and employee state. Java writes each authoritative complaint transition and its outbox event in one PostgreSQL transaction. Assignment creation is represented as `DESIRED_ASSIGNMENT`; subsequent state changes use ordered `LIFECYCLE` events. Each event persists its UUID, complaint aggregate ID, aggregate version, event type, and idempotency key. Event IDs are stable across retries.

Workers claim events with `FOR UPDATE SKIP LOCKED` only when no lower-version event for that complaint remains outside `COMPLETED`. A delayed event is never discarded because the complaint has moved to a newer version. `DEAD` and `PROCESSING` predecessors intentionally block later events; an operator must repair/retry the predecessor before the stream can advance. On .NET, assignment rows are locked inside a serializable transaction. A new assignment must begin at version 1; subsequent commands must be exactly the prior version plus one. Duplicate command retries replay the prior result when version, key, and command match. Lower versions are stale conflicts; higher versions are gap conflicts. This prevents out-of-order lifecycle application and duplicate assignment creation, while keeping the write atomic within .NET.

There is no cross-database transaction. Consistency is eventual: the Java outbox is the durable source of commands, .NET commits each command atomically with its assignment and version, and Java retries ambiguous results with the same key. Java updates OPEN to ASSIGNED only after successful assignment confirmation and does not increment the stream version as an acknowledgment side effect. Those acknowledgment writes do not create reverse events, so Java/.NET integration does not feed events back into itself. Resolve maps to .NET `COMPLETED`; close/reopen and reassignment are explicit commands.

This update has only unit/build verification. PostgreSQL migration, row-claim concurrency, v1/v2/v3 reordering, crash/timeout recovery, and live .NET API behavior have **not** been exercised. `DESIRED_ASSIGNMENT` is distinguished in the stream but is currently processed in order; safe coalescing is deferred because skipping a version would create a gap for later lifecycle events. The implementation remains partial and not deploy-ready.

## Current implementation (initial recovery slice; not yet complete)

Java persists complaints in PostgreSQL. Complaint creation now writes a versioned `ASSIGN_COMPLAINT` JSONB event in the same Java transaction. A scheduled worker claims rows with PostgreSQL `FOR UPDATE SKIP LOCKED`, sets an expiring lease, checks for an existing assignment, calls the authenticated .NET assignment API, and records completion or a bounded failure reason. Retries use capped exponential backoff with deterministic jitter; expired claims can be reclaimed after restart. An admin-only endpoint lists dead events and allows explicit retry. A reconciliation scan compares OPEN/ASSIGNED complaints with assignment reads and can enqueue a repair event. Flyway V4 adds `aggregate_version` and the outbox table and indexes.

This slice handles complaint-create assignment recovery and assignment idempotency. It does not yet provide the full guarantee for all lifecycle transitions. Code review found the worker's version check is separate from the .NET write, so a concurrent complaint transition can race after validation; the assignment API does not accept an expected aggregate version. Complaint close/reopen/resolution and admin reassignment are not transactionally emitted as outbox events. Reconciliation currently scans only OPEN/ASSIGNED complaints. Treat the implementation as partial until these consistency gaps are closed.

## Remaining recovery design and known gaps

Write outbox events in the same transaction as every relevant complaint transition and pass expected aggregate version to a version-aware .NET endpoint. The downstream mutation must atomically reject stale versions and deduplicate event IDs. Event processing should acknowledge only the matching event/version. Keep dead-event replay explicit and auditable.

Reconciliation should compare Java complaint states to the .NET assignment state using authenticated service reads. It should repair only documented safe transitions, emit an audit event, and refuse to apply an older aggregate version over newer state. Assignment uniqueness and state-transition checks remain the final duplicate/stale-write guards.

## Required implementation and verification

- Additive Flyway migration and disposable PostgreSQL apply/rollback validation.
- Transactional complaint-plus-outbox writes for create, close, reopen, resolve, and reassignment synchronization.
- Bounded worker concurrency, expiring claims, retry/backoff, timeouts, idempotent handlers, and structured failure logs.
- Version checks and reconciliation with safe/unsafe outcome handling.
- Tests for service outage, restart during claim, duplicate delivery, timeout after downstream success, out-of-order events, and manual recovery.
- Compose integration tests that stop/restart only the isolated assignment service and worker.

## Verification completed

- Full Java suite after JSONB mapping correction: 22 passed, 0 failed.
- V4 applied to a fresh disposable PostgreSQL database and to a representative existing schema with a pre-existing complaint; legacy rows retained version 0.
- In isolated `smx-phase4`, complaint creation succeeded while .NET was stopped and left a pending/retrying outbox event. After restart and provisioning a matching available employee, the event completed and exactly one assignment existed.
- Reclaimed an expired PROCESSING lease, redelivered the same event, and verified the existing assignment prevented duplicate creation.
- Exercised two concurrent PostgreSQL claim transactions; the second `SKIP LOCKED` query did not claim the locked event.
- A stale event was completed as superseded without increasing assignment count.
- Database volume `smx-phase4_postgres_data` was preserved.

## Not yet verified or implemented

- Versioned lifecycle commands and atomic complaint/outbox transitions were added to the working tree but are not compiled or runtime-verified. The outbox remains partial and not deploy-ready.
- Current blockers: Git fetch cannot write `.git/FETCH_HEAD` (`Permission denied`, deny-write ACL entries exist on `.git`); GitHub CLI has no authenticated host; Maven wrapper bootstrap cannot access Maven Central; NuGet restore fails `NU1301` due to TLS credential availability. No lock was deleted and no Git commit or push was made.

- Crash during active downstream call with late success, timeout-after-success, and a new version-aware downstream contract.
- Atomic outbox records for close/reopen, employee resolution, and admin reassignment.
- Reconciliation of every inconsistent assignment/complaint status, including safe handling of terminal states.
- API-level validation of admin retry and auditing of operator-triggered replay.
- Commit and push of this local outbox implementation; pending source fixes and GitHub transport access prevent claiming it complete.

## Verification update (2026-12-14)

- Final Java `mvn clean test`: **24 tests passed, 0 failed, 0 errors, 0 skipped**.
- .NET test project: **10 discovered, 10 passed, 0 failed, 0 skipped**; .NET service build: **0 warnings, 0 errors**. NU1900 is advisory-feed metadata only.
- Frontend lint and build passed; Playwright listed 4 tests but no browser assertions ran. Python/PHP runtimes are unavailable.
- No PostgreSQL integration test ran. Local PostgreSQL requires a password that is not configured; Docker Engine access is denied. The V5 migration is un-applied and unverified. Unit mocks/build results do not establish event-order concurrency or restart recovery.
- `git fetch origin` succeeded via the supported elevated execution path. Current local HEAD remains `2bb0f83`; fetched `origin/main` is `43eac81`. No merge/rebase was attempted over the dirty tree.
- Changes remain uncommitted and unpushed while required distributed integration tests are blocked.

## Final reliability rerun (2026-12-14)

The rebuilt `smx-phase5` services are healthy and use `smx-phase5_postgres_data`; the `smx-phase4_postgres_data` volume remains preserved. Flyway history is successful through V5. Ordered event claims, gap blocking/repair, duplicate and stale request handling, worker lease reclamation, and concurrent PostgreSQL `SKIP LOCKED` claims were exercised in earlier runs. Live admin reassignment eventually completed: complaint 5 and .NET assignment both show version 6 / ASSIGNED / employee 5.

This does not establish full reconciliation. Complaint 1 in the disposable DB has a pending Java desired-assignment event while .NET already has an assignment at version 5. Full reconcile behavior, concurrent closure versus reassignment, and actual worker crash after downstream commit before Java acknowledgment remain unverified. No legacy-schema migration or restore/rollback test was completed. Do not mark deploy-ready.

## Stale-version reconciliation finding (2026-12-14)

Complaint 1's only Java event is `DESIRED_ASSIGNMENT` v1, now DEAD after 12 HTTP 409 responses. Java stores complaint status ASSIGNED at aggregate version 1. .NET has one assignment at lifecycle version 5, status IN_PROGRESS, last command REOPENED, assigned to Finance. The old event's payload requests Customer Support. Therefore this is not proven to be an applied/satisfied effect even though an assignment exists. Replaying v1 would be stale and is now rejected with HTTP 409 by the admin retry endpoint; status and attempt count remain unchanged.

This safely prevents regression and endless automated retry, but does not reconcile the two records. The existing dead-event list provides visibility; a coordinated manual repair operation with an audit reason and a version-aware downstream snapshot is still required. Do not directly patch either database or retry the v1 command. Phase 5 remains blocked.

## Backup and restore check

A custom-format `pg_dump` of the disposable `smx-phase5` database was restored to a separate temporary database. Verification found 5 complaints, 14 outbox rows, Flyway V0–V5 and the .NET lifecycle migration history. Temporary restore database(s) and dump files were removed. Existing PostgreSQL volumes were not altered. Representative legacy migration and production restore rehearsal remain outstanding.

## Live concurrency and restart verification (2026-12-14)

Four live API races on disposable complaint 5 paired owner close with admin reassign. Every close returned HTTP 200 and every competing reassignment returned HTTP 400. After asynchronous outbox processing settled, Java and .NET both stored CLOSED at matching lifecycle version, one assignment remained, and all lifecycle events through v21 were COMPLETED.

For ambiguous downstream commit recovery, Java was stopped after .NET had committed the close. The already completed Java event was fault-injected as an expired PROCESSING lease in the disposable test DB, then Java restarted. The worker replayed the same command/key; .NET returned the existing assignment; Java marked the event complete. Final .NET state stayed CLOSED at v21 with exactly one assignment. This validates replay/idempotency using the real services, with database lease fault injection standing in for the crash window.

Complaint 1 remains unresolved and visible: the Java v1 desired assignment targets Customer Support; the existing .NET assignment is Finance at version 5. The admin retry guard returns HTTP 409 and leaves it DEAD/attempts 12. Do not retry or auto-complete based only on assignment existence. A controlled audited manual reconciliation implementation remains required.

### Why complaint 1 was missed by reconciliation

The current reconciler only scans Java complaints in OPEN/ASSIGNED. For an existing .NET assignment it calls `reconcileAssignmentFound`, which only promotes Java OPEN to ASSIGNED when the aggregate version matches. It does not inspect DEAD events or compare the event's desired department/employee with the downstream assignment. `hasPendingAssignmentEvent` ignores DEAD, while `queueAssignmentReconciliation` refuses another event at the same event type/version due the unique index. The former assignment DTO also omitted downstream lifecycle version. The DTO now exposes the version/key/command and admin retry checks them, but there is still no audited command that reconciles an irreconcilable version/department mismatch. Complaint 1 remains manual-review-required.

The attempted Java OSV Scanner image pull failed with a TLS decoding error from GHCR, and Docker Scout reports that an authenticated Docker account is required. Java/container advisory results remain unverified.

## Admin reconciliation preview (2026-12-14)

`GET /api/admin/recovery/events/complaints/{complaintId}/preview` is protected by the existing `ROLE_ADMIN` method guard. It reads the Java complaint and all outbox events plus the .NET assignment record. The response includes both lifecycle versions, states, assignment/employee IDs and department, last command, requested department, event IDs/types/statuses/attempt counts, a SHA-256 state fingerprint, diagnosis, and a proposed disposition. Idempotency keys are compared internally and represented by SHA-256 fingerprints in the response; detailed failure strings are summarized as a presence flag.

The endpoint is strictly read-only. It does not repair the two databases or promise atomicity between them. Complaint 1 diagnoses as conflicting assignment decision / manual review: the dead v1 desired assignment targets Customer Support, while the current .NET record is Finance at v5 and its command key has no matching Java event. The missing intermediate command history prevents proving the correct assignment intent. The disposable database also had no Customer Support employee. Therefore no repair proposal is safe to approve and complaint 1 was not modified.

The initial preview-only implementation was diagnostic and not an audited workflow. The bounded BLOCKED_MANUAL operation added afterward is described below. It preserves complaint and assignment records; it is not a repair-capable cross-service workflow, so do not edit either database directly or retry the dead v1 event.

## Audited BLOCKED_MANUAL disposition (2026-12-14)

V6 now defines an additive `reconciliation_operations` audit table. Admin routes create a proposal only for the server-selected `BLOCKED_MANUAL` action, store the exact preview fingerprint and source/downstream versions, and require a different administrator to approve. Approval and execution each retrieve a fresh Java/.NET/outbox preview; a fingerprint mismatch cancels the operation. Execution records `APPLYING` then `BLOCKED_MANUAL` in the Java transaction without changing complaint state, assignment state, lifecycle versions, or the original DEAD event. Repeated proposals with the same idempotency key and repeated execution return the existing operation. Actor IDs and timestamps are retained for request, approval, execution, and cancellation; operation and downstream idempotency keys are exposed only as fingerprints.

This is an auditable hold and escalation outcome, not a repair. There is deliberately no .NET recovery mutation endpoint because complaint 1 has no provable desired employee and no eligible Customer Support employee. The proposal cannot accept status/version/employee mutations from a caller. The broader two-service prepare/commit repair protocol, automated restart/ambiguous-commit integration suite, and migration V6 validation remain required before any repair-capable action is added. Do not supersede the DEAD event for a blocked operation.

## Verification continuation (2026-12-15)

### Current-source reliability pass (2026-12-15)

An isolated current-source Compose project passed 25 API and database-backed checks. It exercised two-administrator approval, stale fingerprints, concurrent approval and cancellation, audit persistence, Java restart persistence for a `BLOCKED_MANUAL` operation, and a complete assignment → progress → resolve → close → reopen → reassignment lifecycle. A .NET API check covered duplicate version-1 replay, missing-version rejection, and delayed stale-command rejection. All six isolated services were healthy.

The integration run exposed an actual defect: the authenticated Java complaint status path permitted `RESOLVED` at the controller but omitted the `IN_PROGRESS` → `RESOLVED` transition from its service-level state machine. The service transition is now included and regression-tested. Automatic reconciliation was also changed to treat `DEAD` desired-assignment events as an explicit quarantine, so it does not queue replacement work around a manual review decision.

The repeatable integration script also passed on the GitHub Linux runner (Actions run `49401519092`, attempt 2; 25/25). Its first CI attempt showed PowerShell Core disposes HTTP error response content; the test harness now uses non-throwing HTTP status responses when the runtime supports them. The workflow does not simulate worker crash-after-commit or expired-lease recovery, so those behaviors remain unverified by automated integration.

Recovery scope remains limited to audited `BLOCKED_MANUAL`. It does not repair Java/.NET assignment state, supersede complaint 1's DEAD event, or claim atomic cross-database mutation. Complaint 1 remains unchanged. True lost-response and worker-crash recovery, lease reclamation, concurrent `SKIP LOCKED` claims, and automated closure/reassignment race tests remain outstanding.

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

## Final hardening status (2026-12-16)

`BLOCKED_MANUAL` records an audited manual disposition and preserves the source `DEAD` event, complaint row, and assignments. It does not execute a repair across Java and .NET. Complaint 1 remains unchanged; no missing command history was invented.

The current Compose suite remains at **25 checks**. It verifies manual-hold survival after Java restart, duplicate .NET command idempotency, rejection of version gaps and delayed stale commands, and ordinary lifecycle flow. It does not yet automate ambiguous downstream commit/lost response, Java crash before acknowledgement, lease expiry/reclaim, concurrent PostgreSQL `SKIP LOCKED` claims, or a deterministic close/reassignment race with downstream-state and audit assertions. These are release blockers even though related scenarios were exercised manually in earlier disposable sessions.

Not verified in this continuation: repeatable database-backed concurrent-approval tests, the full distributed race/crash/reconciliation matrix, rebuilding/recreating all six Compose services from current source, Docker image advisory scanning, and a successful Java dependency advisory feed scan. The six existing containers being healthy does not establish source/image alignment. Java and container advisories remain unverified; NuGet advisory metadata is unavailable. The worktree remains uncommitted and unpushed; no CI run or PR exists. **Phase 5 is not release-ready.**

# Distributed recovery status

Date: 2026-12-13

## Current implementation

Java persists complaints in PostgreSQL and calls classification and assignment services synchronously. Assignment rows live in the shared PostgreSQL database but are managed by the .NET service. Java and .NET enforce unique complaint assignment and transactional locking within assignment operations. Complaint state and assignment state are still changed across service boundaries without a durable event record.

Idempotency keys make complaint creation retries safer, and assignment creation is unique by complaint. These mechanisms do not recover work after Java stops between a complaint commit and the .NET call, nor after one side succeeds while the caller times out. A durable worker, reconciliation, and controlled dead-letter recovery are not implemented yet.

## Intended recovery design (not implemented)

Use a PostgreSQL outbox row written in the same Java transaction as each complaint state transition. An event should include an immutable event ID, complaint ID, aggregate version, event type, payload, attempt count, next-attempt time, claim lease, processed timestamp, and bounded failure reason. Workers should claim batches with `FOR UPDATE SKIP LOCKED`, commit a lease before calling .NET, use the complaint ID as the idempotency key downstream, and acknowledge only the matching event/version. Retry delays should grow exponentially with a cap and jitter. Events that exceed the configured retry budget should remain inspectable and require an explicit controlled replay operation.

Reconciliation should compare Java complaint states to the .NET assignment state using authenticated service reads. It should repair only documented safe transitions, emit an audit event, and refuse to apply an older aggregate version over newer state. Assignment uniqueness and state-transition checks remain the final duplicate/stale-write guards.

## Required implementation and verification

- Additive Flyway migration and disposable PostgreSQL apply/rollback validation.
- Transactional complaint-plus-outbox writes for create, close, reopen, resolve, and reassignment synchronization.
- Bounded worker concurrency, expiring claims, retry/backoff, timeouts, idempotent handlers, and structured failure logs.
- Version checks and reconciliation with safe/unsafe outcome handling.
- Tests for service outage, restart during claim, duplicate delivery, timeout after downstream success, out-of-order events, and manual recovery.
- Compose integration tests that stop/restart only the isolated assignment service and worker.

Phase 5 currently has not implemented or verified this design. Do not interpret this document as a recovery guarantee.

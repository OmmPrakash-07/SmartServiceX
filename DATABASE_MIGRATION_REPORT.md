# Database migration report

Date: 2026-12-13
Scope: disposable Compose PostgreSQL only. No production database was accessed.

## Schema ownership

- Java owns users, complaints, password reset tokens, and Flyway history.
- .NET owns employees, assignments, and EF migration history.
- PHP reporting reads complaint aggregates from PostgreSQL; it has no migration runner.
- The Compose development stack intentionally shares one PostgreSQL database/schema. EF creates its tables before Java starts; Compose configures Flyway baseline version `0` so Java's V1/V2 migrations are applied without marking the Java schema as already current.
- Production baseline behavior is not enabled by this Compose setting. Compare each existing schema and explicitly review a baseline before production rollout.

## Validation performed

- Fresh disposable database: Java Flyway applied versions V1 and V2 successfully without a baseline.
- Shared disposable database initialized by EF: EF migrations `20261004203009_InitialCreate` and `20261213000100_AssignmentUniqueness` applied; Java Flyway baseline 0 then applied V1 and V2. Hibernate validation completed.
- Schema contained Java and .NET tables plus both migration history tables.
- Confirmed unique assignment complaint ID index, unique employee email, unique Java employee mapping, and complaint idempotency-key index.
- Ran `database/check_duplicate_assignment_complaint_ids.sql`; zero duplicate rows.
- Main disposable Compose database remains available in `smx-phase4_postgres_data`. It was not deleted. No destructive rollback was executed.

## Apply safely

1. Take and verify a database backup; record the current schema and migration-history rows.
2. Run `database/check_duplicate_assignment_complaint_ids.sql` and all other documented preflight SQL read-only. Resolve duplicates before creating a unique index.
3. Validate against a disposable copy using the exact release artifacts and environment variables.
4. For production Java schemas, compare tables with Flyway V1/V2 and choose a reviewed `baselineVersion`; do not copy Compose's baseline setting blindly.
5. Apply .NET EF migrations as an explicit release operation. Compose runs them automatically only when `ASPNETCORE_ENVIRONMENT=Development`.
6. Verify migration histories, foreign keys, unique indexes, row counts, and application health after deployment.

## Rollback and recovery

Migrations are additive and no tested down migration was executed. Do not delete migration history, drop tables, or roll back production data automatically. Prefer a forward-fix migration. If a release must be reverted, stop writes, restore the verified backup to a separate recovery database, validate it, and use an operator-reviewed cutover plan. The prior shared schema required both EF and Flyway histories; rollback must account for both services.

## Phase 5 final hardening rerun (2026-12-16)

No migration or restore operation was run in this continuation because the local Docker service was stopped and could not be started. Earlier disposable verification recorded above remains the evidence for fresh Flyway V1–V6, V5-to-V6 upgrade, and V6 backup/restore. The latest CI Compose run (`49403031242`) rebuilt and exercised the existing integration suite but did not run the dedicated backup/restore workflow. Do not treat CI pass as a new restore result. Existing PostgreSQL volumes were left untouched; complaint 1 history was not fabricated.

ALTER TABLE outbox_events DROP CONSTRAINT ck_outbox_event_status;
ALTER TABLE outbox_events
    ADD CONSTRAINT ck_outbox_event_status
    CHECK (status IN ('PENDING', 'PROCESSING', 'COMPLETED', 'DEAD', 'SUPERSEDED'));

CREATE TABLE reconciliation_operations (
    id UUID PRIMARY KEY,
    complaint_id BIGINT NOT NULL REFERENCES complaints(id),
    dead_event_id UUID REFERENCES outbox_events(id),
    preview_fingerprint VARCHAR(64) NOT NULL,
    source_lifecycle_version BIGINT NOT NULL,
    source_status VARCHAR(32) NOT NULL,
    downstream_lifecycle_version BIGINT,
    downstream_assignment_id INTEGER,
    downstream_status VARCHAR(32),
    downstream_last_command VARCHAR(32),
    downstream_idempotency_fingerprint VARCHAR(64),
    downstream_employee_id INTEGER,
    downstream_department VARCHAR(100),
    compensation_type VARCHAR(40) NOT NULL,
    reason VARCHAR(1000) NOT NULL,
    requesting_admin_id BIGINT NOT NULL REFERENCES users(id),
    approving_admin_id BIGINT REFERENCES users(id),
    approved_at TIMESTAMPTZ,
    executing_admin_id BIGINT REFERENCES users(id),
    execution_started_at TIMESTAMPTZ,
    cancelled_by BIGINT REFERENCES users(id),
    cancelled_at TIMESTAMPTZ,
    execution_state VARCHAR(24) NOT NULL,
    idempotency_key VARCHAR(100) NOT NULL UNIQUE,
    before_state_fingerprint VARCHAR(64) NOT NULL,
    after_state_fingerprint VARCHAR(64),
    attempt_count INTEGER NOT NULL DEFAULT 0,
    last_failure_category VARCHAR(64),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completed_at TIMESTAMPTZ,
    CONSTRAINT ck_reconciliation_action CHECK (compensation_type IN ('BLOCKED_MANUAL')),
    CONSTRAINT ck_reconciliation_state CHECK (execution_state IN
        ('REVIEW_REQUIRED', 'PROPOSED', 'APPROVED', 'APPLYING', 'COMPLETED', 'FAILED_RETRYABLE', 'BLOCKED_MANUAL', 'CANCELLED')),
    CONSTRAINT ck_reconciliation_approval CHECK
        ((approving_admin_id IS NULL AND approved_at IS NULL) OR (approving_admin_id IS NOT NULL AND approved_at IS NOT NULL)),
    CONSTRAINT ck_reconciliation_execution_actor CHECK
        ((executing_admin_id IS NULL AND execution_started_at IS NULL) OR (executing_admin_id IS NOT NULL AND execution_started_at IS NOT NULL)),
    CONSTRAINT ck_reconciliation_attempts CHECK (attempt_count >= 0)
);

CREATE INDEX ix_reconciliation_complaint_history
    ON reconciliation_operations(complaint_id, created_at DESC);
CREATE INDEX ix_reconciliation_recovery
    ON reconciliation_operations(execution_state, updated_at)
    WHERE execution_state IN ('APPROVED', 'APPLYING', 'FAILED_RETRYABLE');

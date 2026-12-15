ALTER TABLE complaints ADD COLUMN aggregate_version BIGINT NOT NULL DEFAULT 0;

CREATE TABLE outbox_events (
    id UUID PRIMARY KEY,
    complaint_id BIGINT NOT NULL REFERENCES complaints(id),
    event_type VARCHAR(64) NOT NULL,
    aggregate_version BIGINT NOT NULL,
    payload JSONB NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    attempts INTEGER NOT NULL DEFAULT 0,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    claimed_until TIMESTAMPTZ,
    failure_reason VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    processed_at TIMESTAMPTZ,
    CONSTRAINT ck_outbox_event_status CHECK (status IN ('PENDING', 'PROCESSING', 'COMPLETED', 'DEAD')),
    CONSTRAINT ux_outbox_complaint_event_version UNIQUE (complaint_id, event_type, aggregate_version)
);

CREATE INDEX ix_outbox_ready ON outbox_events(status, next_attempt_at, created_at)
    WHERE status IN ('PENDING', 'PROCESSING');
CREATE INDEX ix_outbox_complaint ON outbox_events(complaint_id, aggregate_version);

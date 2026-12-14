ALTER TABLE outbox_events ADD COLUMN idempotency_key VARCHAR(100);

UPDATE outbox_events
SET idempotency_key = COALESCE(payload ->> 'idempotencyKey', id::text)
WHERE idempotency_key IS NULL;

ALTER TABLE outbox_events ALTER COLUMN idempotency_key SET NOT NULL;

CREATE UNIQUE INDEX ux_outbox_aggregate_version
    ON outbox_events(complaint_id, aggregate_version);

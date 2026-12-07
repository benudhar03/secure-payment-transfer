CREATE TABLE outbox_events
(
    id              UUID PRIMARY KEY,
    aggregate_type  VARCHAR(50)  NOT NULL,
    aggregate_id    UUID         NOT NULL,
    event_type      VARCHAR(100) NOT NULL,
    payload         JSONB        NOT NULL,
    status          VARCHAR(20)  NOT NULL,
    attempts        INTEGER      NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    next_attempt_at TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    locked_at       TIMESTAMPTZ,
    published_at    TIMESTAMPTZ,
    last_error      VARCHAR(2000),

    CONSTRAINT chk_outbox_status
        CHECK (status IN ('PENDING', 'PROCESSING', 'PUBLISHED')),

    CONSTRAINT chk_outbox_attempts
        CHECK (attempts >= 0),

    CONSTRAINT chk_outbox_payload
        CHECK (jsonb_typeof(payload) = 'object'),

    CONSTRAINT chk_outbox_published_at
        CHECK (
            (status = 'PUBLISHED' AND published_at IS NOT NULL)
                OR
            (status <> 'PUBLISHED' AND published_at IS NULL)
            )
);

-- Efficiently finds events ready for publishing.
CREATE INDEX idx_outbox_pending
    ON outbox_events (next_attempt_at, created_at) WHERE status = 'PENDING';

-- Supports recovery of events abandoned in PROCESSING.
CREATE INDEX idx_outbox_processing_locked
    ON outbox_events (locked_at) WHERE status = 'PROCESSING';

-- Supports investigation and lookup by business aggregate.
CREATE INDEX idx_outbox_aggregate
    ON outbox_events (aggregate_type, aggregate_id, created_at);

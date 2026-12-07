CREATE TABLE outbox_events
(
    id               UUID PRIMARY KEY,
    aggregate_type   VARCHAR(80)   NOT NULL,
    aggregate_id     VARCHAR(100)  NOT NULL,
    event_type       VARCHAR(120)  NOT NULL,
    topic_name       VARCHAR(200)  NOT NULL,
    message_key      VARCHAR(200)  NOT NULL,
    payload          JSONB         NOT NULL,
    status           VARCHAR(20)   NOT NULL,
    attempts         INTEGER       NOT NULL DEFAULT 0,
    created_at       TIMESTAMPTZ   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    next_attempt_at  TIMESTAMPTZ   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    locked_until     TIMESTAMPTZ,
    published_at     TIMESTAMPTZ,
    last_error       VARCHAR(2000),

    CONSTRAINT chk_outbox_status CHECK (status IN ('NEW', 'PROCESSING', 'PUBLISHED')),
    CONSTRAINT chk_outbox_attempts CHECK (attempts >= 0)
);

CREATE INDEX idx_outbox_claimable
    ON outbox_events (status, next_attempt_at, created_at);

CREATE INDEX idx_outbox_aggregate
    ON outbox_events (aggregate_type, aggregate_id, created_at);

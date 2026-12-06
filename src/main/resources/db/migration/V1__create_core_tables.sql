-- ---------------------------------------------------------------------
-- Accounts
-- ---------------------------------------------------------------------
CREATE TABLE accounts
(
    id              BIGSERIAL PRIMARY KEY,
    version         BIGINT         NOT NULL DEFAULT 0,
    customer_id     BIGINT         NOT NULL,
    account_number  VARCHAR(32)    NOT NULL UNIQUE,
    currency        VARCHAR(3)     NOT NULL,
    opening_balance NUMERIC(19, 4) NOT NULL,
    balance         NUMERIC(19, 4) NOT NULL,
    status          VARCHAR(20)    NOT NULL,
    created_at      TIMESTAMPTZ    NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_account_currency
        CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT chk_account_opening_balance
        CHECK (opening_balance >= 0),
    CONSTRAINT chk_account_balance
        CHECK (balance >= 0),
    CONSTRAINT chk_account_status
        CHECK (status IN ('ACTIVE', 'FROZEN', 'CLOSED'))
);

CREATE INDEX idx_accounts_customer
    ON accounts (customer_id);

-- ---------------------------------------------------------------------
-- Transfers
-- ---------------------------------------------------------------------
CREATE TABLE transfers
(
    id              UUID PRIMARY KEY,
    idempotency_key VARCHAR(128)   NOT NULL UNIQUE,
    from_account_id BIGINT         NOT NULL REFERENCES accounts (id),
    to_account_id   BIGINT         NOT NULL REFERENCES accounts (id),
    amount          NUMERIC(19, 4) NOT NULL,
    currency        VARCHAR(3)     NOT NULL,
    status          VARCHAR(30)    NOT NULL,
    description     VARCHAR(255),
    created_at      TIMESTAMPTZ    NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_transfer_amount
        CHECK (amount > 0),
    CONSTRAINT chk_transfer_different_accounts
        CHECK (from_account_id <> to_account_id),
    CONSTRAINT chk_transfer_currency
        CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT chk_transfer_status
        CHECK (status IN ('PENDING', 'COMPLETED', 'FAILED'))
);

CREATE INDEX idx_transfers_from_created
    ON transfers (from_account_id, created_at DESC);

CREATE INDEX idx_transfers_to_created
    ON transfers (to_account_id, created_at DESC);

CREATE INDEX idx_transfers_status
    ON transfers (status);

-- ---------------------------------------------------------------------
-- Ledger (append-only double-entry records)
-- ---------------------------------------------------------------------
CREATE TABLE ledger_entries
(
    id          BIGSERIAL PRIMARY KEY,
    transfer_id UUID           NOT NULL REFERENCES transfers (id),
    account_id  BIGINT         NOT NULL REFERENCES accounts (id),
    entry_type  VARCHAR(10)    NOT NULL,
    amount      NUMERIC(19, 4) NOT NULL,
    currency    VARCHAR(3)     NOT NULL,
    created_at  TIMESTAMPTZ    NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_ledger_entry_type
        CHECK (entry_type IN ('DEBIT', 'CREDIT')),
    CONSTRAINT chk_ledger_amount
        CHECK (amount > 0),
    CONSTRAINT chk_ledger_currency
        CHECK (currency ~ '^[A-Z]{3}$'),
    -- At most one DEBIT and one CREDIT per transfer. Also serves lookups by transfer_id.
    CONSTRAINT uq_ledger_transfer_type
        UNIQUE (transfer_id, entry_type)
);

CREATE INDEX idx_ledger_account_created
    ON ledger_entries (account_id, created_at DESC);

-- ---------------------------------------------------------------------
-- Payments
-- ---------------------------------------------------------------------
CREATE TABLE payments
(
    id                 UUID PRIMARY KEY,
    idempotency_key    VARCHAR(128)   NOT NULL UNIQUE,
    merchant_reference VARCHAR(100)   NOT NULL,
    amount             NUMERIC(19, 4) NOT NULL,
    captured_amount    NUMERIC(19, 4) NOT NULL DEFAULT 0,
    currency           VARCHAR(3)     NOT NULL,
    network            VARCHAR(30)    NOT NULL,
    status             VARCHAR(30)    NOT NULL,
    external_reference VARCHAR(100),
    created_at         TIMESTAMPTZ    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         TIMESTAMPTZ    NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_payment_amount
        CHECK (amount > 0),
    CONSTRAINT chk_payment_captured_amount
        CHECK (captured_amount >= 0 AND captured_amount <= amount),
    CONSTRAINT chk_payment_currency
        CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT chk_payment_network
        CHECK (network IN ('VISA', 'MASTERCARD', 'AMEX', 'DISCOVER', 'RUPAY')),
    -- VERIFY against the PaymentStatus enum
    CONSTRAINT chk_payment_status
        CHECK (status IN ('INITIATED', 'PENDING', 'AUTHORIZED', 'CAPTURED',
                          'PARTIALLY_REFUNDED', 'REFUND_PENDING', 'REFUNDED',
                          'REVERSED', 'FAILED'))
);

CREATE INDEX idx_payments_merchant_reference
    ON payments (merchant_reference);

CREATE INDEX idx_payments_status
    ON payments (status);

CREATE INDEX idx_payments_external_reference
    ON payments (external_reference);

-- ---------------------------------------------------------------------
-- Refunds
-- ---------------------------------------------------------------------
CREATE TABLE refunds
(
    id                 UUID PRIMARY KEY,
    payment_id         UUID           NOT NULL REFERENCES payments (id),
    amount             NUMERIC(19, 4) NOT NULL,
    status             VARCHAR(30)    NOT NULL,
    external_reference VARCHAR(100),
    idempotency_key    VARCHAR(128),
    created_at         TIMESTAMPTZ    NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_refund_amount
        CHECK (amount > 0),
    CONSTRAINT chk_refund_status
        CHECK (status IN ('SUCCESS', 'PENDING', 'FAILED'))
);

-- Replay protection; its leading column (payment_id) also serves lookups by payment.
CREATE UNIQUE INDEX uq_refunds_payment_idempotency_key
    ON refunds (payment_id, idempotency_key);

CREATE INDEX idx_refunds_status
    ON refunds (status);

-- ---------------------------------------------------------------------
-- Webhook events
-- ---------------------------------------------------------------------
CREATE TABLE webhook_events
(
    id                BIGSERIAL PRIMARY KEY,
    provider          VARCHAR(50)  NOT NULL,
    event_id          VARCHAR(150) NOT NULL,
    event_type        VARCHAR(50)  NOT NULL,
    payment_reference VARCHAR(100) NOT NULL,
    status            VARCHAR(20)  NOT NULL,
    raw_payload       TEXT         NOT NULL,
    failure_reason    VARCHAR(1000),
    received_at       TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    processed_at      TIMESTAMPTZ,
    retry_count       INTEGER      NOT NULL DEFAULT 0,

    -- Duplicate-delivery protection; its leading column (provider) also serves lookups by provider.
    CONSTRAINT uk_webhook_provider_event
        UNIQUE (provider, event_id),
    CONSTRAINT chk_webhook_retry_count
        CHECK (retry_count >= 0),
    -- VERIFY against the WebhookEventStatus enum
    CONSTRAINT chk_webhook_status
        CHECK (status IN ('RECEIVED', 'PROCESSED', 'FAILED'))
);

CREATE INDEX idx_webhook_payment_reference
    ON webhook_events (payment_reference);

CREATE INDEX idx_webhook_status
    ON webhook_events (status);

-- ---------------------------------------------------------------------
-- Reconciliation runs
-- ---------------------------------------------------------------------
CREATE TABLE reconciliation_runs
(
    id                       BIGSERIAL PRIMARY KEY,
    ran_at                   TIMESTAMPTZ    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completed_at             TIMESTAMPTZ,
    status                   VARCHAR(20)    NOT NULL,

    -- Payment reconciliation metrics
    total_payments           BIGINT         NOT NULL DEFAULT 0,
    pending_payments         BIGINT         NOT NULL DEFAULT 0,
    failed_payments          BIGINT         NOT NULL DEFAULT 0,

    -- Internal ledger reconciliation metrics
    total_debits             NUMERIC(19, 4) NOT NULL DEFAULT 0,
    total_credits            NUMERIC(19, 4) NOT NULL DEFAULT 0,
    unbalanced_transfers     INTEGER        NOT NULL DEFAULT 0,
    missing_ledger_transfers INTEGER        NOT NULL DEFAULT 0,
    account_mismatches       INTEGER        NOT NULL DEFAULT 0,

    CONSTRAINT chk_reconciliation_status
        CHECK (status IN ('RUNNING', 'BALANCED', 'MISMATCH', 'FAILED')),
    CONSTRAINT chk_reconciliation_counts
        CHECK (total_payments >= 0
            AND pending_payments >= 0
            AND failed_payments >= 0
            AND unbalanced_transfers >= 0
            AND missing_ledger_transfers >= 0
            AND account_mismatches >= 0)
);

CREATE INDEX idx_reconciliation_ran_at
    ON reconciliation_runs (ran_at DESC);

CREATE INDEX idx_reconciliation_status
    ON reconciliation_runs (status);
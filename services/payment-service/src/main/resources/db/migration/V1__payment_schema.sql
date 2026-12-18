-- Payment attempts: one row per RequestPayment / RequestRefund message handled.
-- For a PAYMENT attempt the "paymentId" published to other services is its id;
-- for a REFUND attempt related_payment_id points to the refunded PAYMENT attempt.
CREATE TABLE payment_attempts (
    id                  UUID PRIMARY KEY,
    kind                VARCHAR(16)  NOT NULL CHECK (kind IN ('PAYMENT', 'REFUND')),
    order_id            VARCHAR(64)  NOT NULL,
    related_payment_id  UUID,
    amount_cents        BIGINT       NOT NULL CHECK (amount_cents > 0),
    currency            VARCHAR(3)   NOT NULL,
    status              VARCHAR(16)  NOT NULL CHECK (status IN ('PENDING', 'COMPLETED', 'DECLINED', 'UNAVAILABLE')),
    provider_ref        VARCHAR(128),
    failure_reason      VARCHAR(255),
    request_event_id    UUID         NOT NULL,
    created_at          TIMESTAMPTZ  NOT NULL,
    updated_at          TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uq_payment_attempts_request_event UNIQUE (request_event_id),
    CONSTRAINT ck_refund_has_payment CHECK (kind = 'PAYMENT' OR related_payment_id IS NOT NULL)
);

CREATE INDEX idx_payment_attempts_order ON payment_attempts (order_id, kind, status);
CREATE INDEX idx_payment_attempts_related ON payment_attempts (related_payment_id) WHERE related_payment_id IS NOT NULL;

-- Idempotent consumer: ids of the inbound messages that were fully handled.
CREATE TABLE processed_events (
    event_id      UUID PRIMARY KEY,
    message_type  VARCHAR(64) NOT NULL,
    processed_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Transactional outbox: written in the same transaction as the attempt, relayed to RabbitMQ afterwards.
CREATE TABLE outbox (
    id            UUID PRIMARY KEY,
    message_type  VARCHAR(64)  NOT NULL,
    routing_key   VARCHAR(128) NOT NULL,
    payload       JSONB        NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL,
    published_at  TIMESTAMPTZ,
    attempts      INTEGER      NOT NULL DEFAULT 0,
    last_error    VARCHAR(512)
);

CREATE INDEX idx_outbox_unpublished ON outbox (created_at) WHERE published_at IS NULL;
-- EventHub booking-order-service schema (event sourcing + CQRS read models + transactional outbox)

-- ---------------------------------------------------------------------------
-- Append-only event journal
-- ---------------------------------------------------------------------------
CREATE TABLE event_journal (
    position        BIGSERIAL PRIMARY KEY,
    stream_id       TEXT        NOT NULL,
    stream_version  BIGINT      NOT NULL,
    event_id        UUID        NOT NULL,
    type            TEXT        NOT NULL,
    schema_version  INT         NOT NULL,
    payload         JSONB       NOT NULL,
    traceparent     TEXT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_event_journal_event_id UNIQUE (event_id),
    CONSTRAINT uq_event_journal_stream_version UNIQUE (stream_id, stream_version)
);

CREATE INDEX idx_event_journal_stream ON event_journal (stream_id, stream_version);

-- ---------------------------------------------------------------------------
-- Inventory (write model, pessimistically locked during holds)
-- ---------------------------------------------------------------------------
CREATE TABLE stock_lines (
    ticket_type_id   TEXT        PRIMARY KEY,
    event_id         TEXT        NOT NULL,
    organizer_id     TEXT        NOT NULL,
    capacity         INT         NOT NULL,
    held             INT         NOT NULL DEFAULT 0,
    sold             INT         NOT NULL DEFAULT 0,
    price_cents      BIGINT      NOT NULL,
    currency         TEXT        NOT NULL,
    event_starts_at  TIMESTAMPTZ NOT NULL,
    version          BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT chk_stock_no_oversell CHECK (held + sold <= capacity),
    CONSTRAINT chk_stock_non_negative CHECK (held >= 0 AND sold >= 0)
);

CREATE INDEX idx_stock_lines_event ON stock_lines (event_id);

-- ---------------------------------------------------------------------------
-- Transactional outbox
-- ---------------------------------------------------------------------------
CREATE TABLE outbox_messages (
    id            BIGSERIAL PRIMARY KEY,
    message_id    UUID        NOT NULL,
    aggregate_id  TEXT        NOT NULL,
    routing_key   TEXT        NOT NULL,
    type          TEXT        NOT NULL,
    payload       JSONB       NOT NULL,
    traceparent   TEXT,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    sent_at       TIMESTAMPTZ,
    attempts      INT         NOT NULL DEFAULT 0,
    CONSTRAINT uq_outbox_message_id UNIQUE (message_id)
);

CREATE INDEX idx_outbox_unsent ON outbox_messages (id) WHERE sent_at IS NULL;

-- ---------------------------------------------------------------------------
-- Idempotency guard for inbound integration messages
-- ---------------------------------------------------------------------------
CREATE TABLE processed_events (
    event_id     UUID        NOT NULL,
    consumer     TEXT        NOT NULL,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (event_id, consumer)
);

-- ---------------------------------------------------------------------------
-- Order lookup index (cancellation by event + expiry sweeps)
-- ---------------------------------------------------------------------------
CREATE TABLE order_event_index (
    order_id        TEXT        PRIMARY KEY,
    event_id        TEXT        NOT NULL,
    ticket_type_id  TEXT        NOT NULL,
    quantity        INT         NOT NULL,
    status          TEXT        NOT NULL,
    held_until      TIMESTAMPTZ,
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_order_index_event_status ON order_event_index (event_id, status);
CREATE INDEX idx_order_index_expiry ON order_event_index (status, held_until);

-- ---------------------------------------------------------------------------
-- Ticket lookup (code -> order, check-in state)
-- ---------------------------------------------------------------------------
CREATE TABLE ticket_lookup (
    ticket_code    TEXT        PRIMARY KEY,
    order_id       TEXT        NOT NULL,
    event_id       TEXT        NOT NULL,
    ticket_type_id TEXT        NOT NULL,
    attendee_id    TEXT        NOT NULL,
    checked_in     BOOLEAN     NOT NULL DEFAULT FALSE,
    checked_in_at  TIMESTAMPTZ
);

CREATE INDEX idx_ticket_lookup_order ON ticket_lookup (order_id);

-- ---------------------------------------------------------------------------
-- CQRS organizer dashboard read model
-- ---------------------------------------------------------------------------
CREATE TABLE organizer_dashboard (
    ticket_type_id TEXT    PRIMARY KEY,
    event_id       TEXT    NOT NULL,
    capacity       INT     NOT NULL DEFAULT 0,
    held           INT     NOT NULL DEFAULT 0,
    sold           INT     NOT NULL DEFAULT 0,
    revenue_cents  BIGINT  NOT NULL DEFAULT 0
);

CREATE INDEX idx_dashboard_event ON organizer_dashboard (event_id);

-- ---------------------------------------------------------------------------
-- Projection checkpoints
-- ---------------------------------------------------------------------------
CREATE TABLE projection_checkpoint (
    name     TEXT   PRIMARY KEY,
    position BIGINT NOT NULL DEFAULT 0
);

INSERT INTO projection_checkpoint (name, position) VALUES ('dashboard', 0);

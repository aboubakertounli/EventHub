CREATE TABLE events (
    id           UUID         PRIMARY KEY,
    organizer_id VARCHAR(100) NOT NULL,
    title        VARCHAR(200) NOT NULL,
    description  TEXT,
    venue        VARCHAR(200),
    city         VARCHAR(100),
    category     VARCHAR(100),
    starts_at    TIMESTAMPTZ,
    status       VARCHAR(20)  NOT NULL
                 CHECK (status IN ('DRAFT', 'SUBMITTED', 'PUBLISHED', 'SUSPENDED', 'CANCELLED')),
    version      BIGINT       NOT NULL DEFAULT 0,
    created_at   TIMESTAMPTZ  NOT NULL,
    published_at TIMESTAMPTZ,
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_events_status_starts_at ON events (status, starts_at);
CREATE INDEX idx_events_organizer ON events (organizer_id);
CREATE INDEX idx_events_city ON events (lower(city));
CREATE INDEX idx_events_category ON events (lower(category));

CREATE TABLE ticket_types (
    id          UUID         PRIMARY KEY,
    event_id    UUID         NOT NULL REFERENCES events (id) ON DELETE CASCADE,
    position    INT          NOT NULL,
    name        VARCHAR(100) NOT NULL,
    price_cents BIGINT       NOT NULL CHECK (price_cents >= 0),
    currency    CHAR(3)      NOT NULL DEFAULT 'MAD',
    capacity    INT          NOT NULL CHECK (capacity > 0)
);

CREATE INDEX idx_ticket_types_event ON ticket_types (event_id, position);

-- Transactional outbox: rows are written in the same transaction as the aggregate change
-- and relayed to RabbitMQ by OutboxRelay.
CREATE TABLE outbox_messages (
    id           UUID         PRIMARY KEY,
    aggregate_id UUID         NOT NULL,
    message_type VARCHAR(100) NOT NULL,
    routing_key  VARCHAR(100) NOT NULL,
    payload      JSONB        NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    published_at TIMESTAMPTZ,
    attempts     INT          NOT NULL DEFAULT 0,
    last_error   TEXT
);

CREATE INDEX idx_outbox_pending ON outbox_messages (created_at, id) WHERE published_at IS NULL;
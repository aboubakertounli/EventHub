-- Send log: one row per notification to deliver, with its delivery state.
CREATE TABLE notification_log (
    id               UUID PRIMARY KEY,
    source_event_id  UUID         NOT NULL,
    source_type      VARCHAR(64)  NOT NULL,
    recipient        VARCHAR(255) NOT NULL,
    template         VARCHAR(64)  NOT NULL,
    payload          JSONB        NOT NULL,
    status           VARCHAR(16)  NOT NULL CHECK (status IN ('PENDING', 'SENT', 'ABANDONED')),
    attempts         INTEGER      NOT NULL DEFAULT 0,
    next_attempt_at  TIMESTAMPTZ  NOT NULL,
    last_error       VARCHAR(512),
    created_at       TIMESTAMPTZ  NOT NULL,
    updated_at       TIMESTAMPTZ  NOT NULL,
    sent_at          TIMESTAMPTZ,
    CONSTRAINT uq_notification_source_recipient UNIQUE (source_event_id, recipient)
);

CREATE INDEX idx_notification_due ON notification_log (next_attempt_at) WHERE status = 'PENDING';
CREATE INDEX idx_notification_status ON notification_log (status);

-- One row per delivery attempt (audit trail of retries).
CREATE TABLE notification_attempts (
    id               BIGSERIAL PRIMARY KEY,
    notification_id  UUID         NOT NULL REFERENCES notification_log (id) ON DELETE CASCADE,
    attempt_no       INTEGER      NOT NULL,
    outcome          VARCHAR(16)  NOT NULL CHECK (outcome IN ('SENT', 'RETRY', 'REJECTED', 'ABANDONED')),
    detail           VARCHAR(512),
    attempted_at     TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_notification_attempts_notification ON notification_attempts (notification_id);

-- Idempotent consumer.
CREATE TABLE processed_events (
    event_id      UUID PRIMARY KEY,
    message_type  VARCHAR(64) NOT NULL,
    processed_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Who holds tickets for which catalog event (built from TicketsIssued), so an EventCancelled
-- (which only carries the catalog event id) can be fanned out to every attendee.
CREATE TABLE ticket_holders (
    catalog_event_id  VARCHAR(64)  NOT NULL,
    order_id          VARCHAR(64)  NOT NULL,
    customer_id       VARCHAR(128) NOT NULL,
    recipient         VARCHAR(255) NOT NULL,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    PRIMARY KEY (catalog_event_id, order_id, recipient)
);

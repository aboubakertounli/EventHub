-- Lets the attendee UI list "my reservations" without replaying every order stream.
ALTER TABLE order_event_index ADD COLUMN attendee_id TEXT;

UPDATE order_event_index o
SET attendee_id = t.attendee_id
FROM ticket_lookup t
WHERE t.order_id = o.order_id
  AND o.attendee_id IS NULL;

CREATE INDEX idx_order_index_attendee ON order_event_index (attendee_id);

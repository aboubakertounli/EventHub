package ma.inpt.eventhub.booking.domain.event;

import java.time.Instant;
import java.util.UUID;

/** A payment was requested for the order (saga: outbox RequestPayment message follows). */
public record PaymentRequested(
        UUID eventId,
        Instant occurredAt,
        String orderId,
        long amountCents,
        String currency,
        String idempotencyKey) implements DomainEvent {

    public static final int SCHEMA_VERSION = 1;

    @Override
    public int schemaVersion() {
        return SCHEMA_VERSION;
    }
}

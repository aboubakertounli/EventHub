package ma.inpt.eventhub.booking.domain.event;

import java.time.Instant;
import java.util.UUID;

/** A refund was requested (saga: outbox RequestRefund message follows). */
public record RefundRequested(
        UUID eventId,
        Instant occurredAt,
        String orderId,
        long amountCents,
        String currency,
        String reason) implements DomainEvent {

    public static final int SCHEMA_VERSION = 1;

    @Override
    public int schemaVersion() {
        return SCHEMA_VERSION;
    }
}

package ma.inpt.eventhub.booking.domain.event;

import java.time.Instant;
import java.util.UUID;

/** Payment was declined; the order fails and its seats are released. */
public record PaymentDeclined(
        UUID eventId,
        Instant occurredAt,
        String orderId,
        String reason) implements DomainEvent {

    public static final int SCHEMA_VERSION = 1;

    @Override
    public int schemaVersion() {
        return SCHEMA_VERSION;
    }
}

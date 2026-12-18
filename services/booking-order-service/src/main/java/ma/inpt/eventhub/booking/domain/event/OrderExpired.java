package ma.inpt.eventhub.booking.domain.event;

import java.time.Instant;
import java.util.UUID;

/** A held order passed its deadline and expired. */
public record OrderExpired(
        UUID eventId,
        Instant occurredAt,
        String orderId) implements DomainEvent {

    public static final int SCHEMA_VERSION = 1;

    @Override
    public int schemaVersion() {
        return SCHEMA_VERSION;
    }
}

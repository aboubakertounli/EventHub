package ma.inpt.eventhub.booking.domain.event;

import java.time.Instant;
import java.util.UUID;

/** Held seats were released back to inventory (expiry, decline, or cancellation). */
public record SeatsReleased(
        UUID eventId,
        Instant occurredAt,
        String orderId,
        String ticketTypeId,
        int quantity,
        String reason) implements DomainEvent {

    public static final int SCHEMA_VERSION = 1;

    @Override
    public int schemaVersion() {
        return SCHEMA_VERSION;
    }
}

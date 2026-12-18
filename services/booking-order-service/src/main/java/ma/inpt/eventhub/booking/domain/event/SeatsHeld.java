package ma.inpt.eventhub.booking.domain.event;

import java.time.Instant;
import java.util.UUID;

/** Seats were held for a brand-new order. First event of an order stream. */
public record SeatsHeld(
        UUID eventId,
        Instant occurredAt,
        String orderId,
        String attendeeId,
        String catalogEventId,
        String ticketTypeId,
        int quantity,
        long unitPriceCents,
        String currency,
        Instant heldUntil) implements DomainEvent {

    public static final int SCHEMA_VERSION = 1;

    @Override
    public int schemaVersion() {
        return SCHEMA_VERSION;
    }
}

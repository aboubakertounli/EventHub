package ma.inpt.eventhub.booking.domain.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Inventory for a ticket type was opened for sale (projection of a published catalog event).
 * Lives on its own stream ("inv:" + ticketTypeId).
 */
public record InventoryOpened(
        UUID eventId,
        Instant occurredAt,
        String catalogEventId,
        String ticketTypeId,
        String organizerId,
        int capacity,
        long priceCents,
        String currency,
        Instant eventStartsAt) implements DomainEvent {

    public static final int SCHEMA_VERSION = 1;

    @Override
    public int schemaVersion() {
        return SCHEMA_VERSION;
    }
}

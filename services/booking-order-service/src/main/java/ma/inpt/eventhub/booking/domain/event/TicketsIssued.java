package ma.inpt.eventhub.booking.domain.event;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Tickets (with their unique codes) were issued for a fulfilled order. */
public record TicketsIssued(
        UUID eventId,
        Instant occurredAt,
        String orderId,
        String catalogEventId,
        String ticketTypeId,
        String attendeeId,
        List<String> ticketCodes) implements DomainEvent {

    public static final int SCHEMA_VERSION = 1;

    public TicketsIssued {
        ticketCodes = ticketCodes == null ? List.of() : List.copyOf(ticketCodes);
    }

    @Override
    public int schemaVersion() {
        return SCHEMA_VERSION;
    }
}

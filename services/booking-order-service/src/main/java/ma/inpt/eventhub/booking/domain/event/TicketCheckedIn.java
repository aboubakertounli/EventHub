package ma.inpt.eventhub.booking.domain.event;

import java.time.Instant;
import java.util.UUID;

/** A single ticket code was checked in at the venue. */
public record TicketCheckedIn(
        UUID eventId,
        Instant occurredAt,
        String orderId,
        String ticketCode,
        String gate) implements DomainEvent {

    public static final int SCHEMA_VERSION = 1;

    @Override
    public int schemaVersion() {
        return SCHEMA_VERSION;
    }
}

package ma.inpt.eventhub.booking.application;

import java.time.Instant;
import java.util.List;

/** Command issued on EventPublished to open inventory for each ticket type. */
public record OpenInventoryCommand(
        String catalogEventId,
        String organizerId,
        Instant eventStartsAt,
        List<TicketType> ticketTypes) {

    public record TicketType(
            String ticketTypeId,
            int capacity,
            long priceCents,
            String currency) {
    }
}

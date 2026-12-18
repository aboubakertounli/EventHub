package ma.inpt.eventhub.catalog.domain;

import java.time.Instant;
import java.util.List;

/** Partial update of a draft event: {@code null} fields are left unchanged. */
public record EventUpdate(
        String title,
        String description,
        String venue,
        String city,
        String category,
        Instant startsAt,
        List<TicketType> ticketTypes) {
}

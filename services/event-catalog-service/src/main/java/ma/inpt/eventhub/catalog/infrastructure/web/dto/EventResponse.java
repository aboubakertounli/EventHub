package ma.inpt.eventhub.catalog.infrastructure.web.dto;

import ma.inpt.eventhub.catalog.domain.Event;
import ma.inpt.eventhub.catalog.domain.EventStatus;
import ma.inpt.eventhub.catalog.domain.TicketType;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record EventResponse(
        UUID id,
        String organizerId,
        String title,
        String description,
        String venue,
        String city,
        String category,
        Instant startsAt,
        EventStatus status,
        List<TicketTypeResponse> ticketTypes,
        long version,
        Instant createdAt,
        Instant publishedAt) {

    public record TicketTypeResponse(UUID id, String name, long priceCents, String currency, int capacity) {

        static TicketTypeResponse from(TicketType t) {
            return new TicketTypeResponse(t.id(), t.name(), t.priceCents(), t.currency(), t.capacity());
        }
    }

    public static EventResponse from(Event e) {
        return new EventResponse(e.id(), e.organizerId(), e.title(), e.description(), e.venue(), e.city(),
                e.category(), e.startsAt(), e.status(),
                e.ticketTypes().stream().map(TicketTypeResponse::from).toList(), e.version(), e.createdAt(),
                e.publishedAt());
    }
}
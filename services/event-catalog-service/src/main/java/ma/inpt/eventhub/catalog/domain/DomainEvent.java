package ma.inpt.eventhub.catalog.domain;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Decisions taken by the {@link Event} aggregate that other bounded contexts must learn about. */
public sealed interface DomainEvent {

    UUID eventId();

    Instant occurredAt();

    /** The event was published for the first time; carries everything booking needs to sell tickets. */
    record Published(
            UUID eventId,
            String organizerId,
            String title,
            String venue,
            String city,
            String category,
            Instant startsAt,
            List<TicketType> ticketTypes,
            Instant occurredAt) implements DomainEvent {

        public Published {
            ticketTypes = List.copyOf(ticketTypes);
        }
    }

    /** A previously published event was cancelled. */
    record Cancelled(UUID eventId, String reason, Instant occurredAt) implements DomainEvent {
    }
}

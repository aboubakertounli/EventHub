package ma.inpt.eventhub.catalog.application.usecase;

import ma.inpt.eventhub.catalog.application.Actor;
import ma.inpt.eventhub.catalog.application.ForbiddenOperationException;
import ma.inpt.eventhub.catalog.application.TicketTypeDraft;
import ma.inpt.eventhub.catalog.application.port.ClockPort;
import ma.inpt.eventhub.catalog.application.port.EventRepository;
import ma.inpt.eventhub.catalog.application.port.TransactionPort;
import ma.inpt.eventhub.catalog.domain.Event;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** An organizer creates a new DRAFT event. */
public class CreateEvent {

    public record Command(Actor actor, String title, String description, String venue, String city,
                          String category, Instant startsAt, List<TicketTypeDraft> ticketTypes) {
    }

    private final EventRepository repository;
    private final ClockPort clock;
    private final TransactionPort tx;

    public CreateEvent(EventRepository repository, ClockPort clock, TransactionPort tx) {
        this.repository = repository;
        this.clock = clock;
        this.tx = tx;
    }

    public Event execute(Command command) {
        if (!command.actor().isAuthenticated() || !command.actor().isOrganizer()) {
            throw new ForbiddenOperationException("Only organizers can create events");
        }
        Event draft = Event.createDraft(UUID.randomUUID(), command.actor().id(), command.title(),
                command.description(), command.venue(), command.city(), command.category(), command.startsAt(),
                TicketTypeDraft.toTicketTypes(command.ticketTypes()), clock.now());
        return tx.execute(() -> repository.save(draft));
    }
}
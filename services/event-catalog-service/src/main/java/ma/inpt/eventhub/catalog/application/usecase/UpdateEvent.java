package ma.inpt.eventhub.catalog.application.usecase;

import ma.inpt.eventhub.catalog.application.Actor;
import ma.inpt.eventhub.catalog.application.EventNotFoundException;
import ma.inpt.eventhub.catalog.application.ForbiddenOperationException;
import ma.inpt.eventhub.catalog.application.TicketTypeDraft;
import ma.inpt.eventhub.catalog.application.port.EventRepository;
import ma.inpt.eventhub.catalog.application.port.TransactionPort;
import ma.inpt.eventhub.catalog.domain.Event;
import ma.inpt.eventhub.catalog.domain.EventUpdate;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** The owning organizer patches a DRAFT event; {@code null} command fields are left unchanged. */
public class UpdateEvent {

    public record Command(Actor actor, UUID eventId, String title, String description, String venue, String city,
                          String category, Instant startsAt, List<TicketTypeDraft> ticketTypes) {
    }

    private final EventRepository repository;
    private final TransactionPort tx;

    public UpdateEvent(EventRepository repository, TransactionPort tx) {
        this.repository = repository;
        this.tx = tx;
    }

    public Event execute(Command command) {
        return tx.execute(() -> {
            Event event = repository.findById(command.eventId())
                    .orElseThrow(() -> new EventNotFoundException(command.eventId()));
            if (!event.isOwnedBy(command.actor().id())) {
                throw new ForbiddenOperationException("Only the owning organizer can update this event");
            }
            event.update(new EventUpdate(command.title(), command.description(), command.venue(), command.city(),
                    command.category(), command.startsAt(), TicketTypeDraft.toTicketTypes(command.ticketTypes())));
            return repository.save(event);
        });
    }
}
package ma.inpt.eventhub.catalog.application.usecase;

import ma.inpt.eventhub.catalog.application.Actor;
import ma.inpt.eventhub.catalog.application.EventNotFoundException;
import ma.inpt.eventhub.catalog.application.ForbiddenOperationException;
import ma.inpt.eventhub.catalog.application.port.ClockPort;
import ma.inpt.eventhub.catalog.application.port.EventPublisher;
import ma.inpt.eventhub.catalog.application.port.EventRepository;
import ma.inpt.eventhub.catalog.application.port.TransactionPort;
import ma.inpt.eventhub.catalog.domain.Event;

import java.util.UUID;

/**
 * Cancels an event (owner or admin). {@code hasSales} is supplied by the caller: the catalog does not know
 * about bookings, so the REST layer passes {@code false} until a sales lookup exists.
 */
public class CancelEvent {

    public record Command(Actor actor, UUID eventId, String reason, boolean hasSales) {
    }

    private final EventRepository repository;
    private final EventPublisher publisher;
    private final ClockPort clock;
    private final TransactionPort tx;

    public CancelEvent(EventRepository repository, EventPublisher publisher, ClockPort clock, TransactionPort tx) {
        this.repository = repository;
        this.publisher = publisher;
        this.clock = clock;
        this.tx = tx;
    }

    public Event execute(Command command) {
        return tx.execute(() -> {
            Event event = repository.findById(command.eventId())
                    .orElseThrow(() -> new EventNotFoundException(command.eventId()));
            if (!command.actor().isAdmin() && !event.isOwnedBy(command.actor().id())) {
                throw new ForbiddenOperationException("Only the owning organizer or an admin can cancel this event");
            }
            return cancel(event, command.reason(), command.hasSales());
        });
    }

    /** Shared with {@link DecideEvent} (REMOVE of a previously published event). Must run in a transaction. */
    Event cancel(Event event, String reason, boolean hasSales) {
        event.cancel(hasSales, reason, clock.now());
        event.pullDomainEvents().forEach(publisher::publish);
        return repository.save(event);
    }
}
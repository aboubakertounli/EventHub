package ma.inpt.eventhub.catalog.application.usecase;

import ma.inpt.eventhub.catalog.application.Actor;
import ma.inpt.eventhub.catalog.application.EventNotFoundException;
import ma.inpt.eventhub.catalog.application.ForbiddenOperationException;
import ma.inpt.eventhub.catalog.application.port.ClockPort;
import ma.inpt.eventhub.catalog.application.port.EventRepository;
import ma.inpt.eventhub.catalog.application.port.TransactionPort;
import ma.inpt.eventhub.catalog.domain.Event;

import java.util.UUID;

/** The owning organizer submits a DRAFT for admin review. */
public class SubmitEvent {

    private final EventRepository repository;
    private final ClockPort clock;
    private final TransactionPort tx;

    public SubmitEvent(EventRepository repository, ClockPort clock, TransactionPort tx) {
        this.repository = repository;
        this.clock = clock;
        this.tx = tx;
    }

    public Event execute(Actor actor, UUID eventId) {
        return tx.execute(() -> {
            Event event = repository.findById(eventId).orElseThrow(() -> new EventNotFoundException(eventId));
            if (!event.isOwnedBy(actor.id())) {
                throw new ForbiddenOperationException("Only the owning organizer can submit this event");
            }
            event.submit(clock.now());
            return repository.save(event);
        });
    }
}
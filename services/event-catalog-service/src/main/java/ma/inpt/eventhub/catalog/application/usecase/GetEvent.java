package ma.inpt.eventhub.catalog.application.usecase;

import ma.inpt.eventhub.catalog.application.Actor;
import ma.inpt.eventhub.catalog.application.EventNotFoundException;
import ma.inpt.eventhub.catalog.application.port.EventRepository;
import ma.inpt.eventhub.catalog.domain.Event;
import ma.inpt.eventhub.catalog.domain.EventStatus;

import java.util.UUID;

/** Anyone may read a PUBLISHED event; other statuses are visible to the owner and admins only (404 otherwise). */
public class GetEvent {

    private final EventRepository repository;

    public GetEvent(EventRepository repository) {
        this.repository = repository;
    }

    public Event execute(Actor actor, UUID eventId) {
        Event event = repository.findById(eventId).orElseThrow(() -> new EventNotFoundException(eventId));
        boolean visible = event.status() == EventStatus.PUBLISHED
                || actor.isAdmin()
                || (actor.isAuthenticated() && event.isOwnedBy(actor.id()));
        if (!visible) {
            throw new EventNotFoundException(eventId);
        }
        return event;
    }
}
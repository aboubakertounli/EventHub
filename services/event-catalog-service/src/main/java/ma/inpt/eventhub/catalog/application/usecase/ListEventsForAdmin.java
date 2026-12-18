package ma.inpt.eventhub.catalog.application.usecase;

import ma.inpt.eventhub.catalog.application.Actor;
import ma.inpt.eventhub.catalog.application.ForbiddenOperationException;
import ma.inpt.eventhub.catalog.application.port.EventRepository;
import ma.inpt.eventhub.catalog.domain.Event;
import ma.inpt.eventhub.catalog.domain.EventStatus;

import java.util.List;

/** Admin moderation queue. {@code status} null returns every event. */
public class ListEventsForAdmin {

    private final EventRepository repository;

    public ListEventsForAdmin(EventRepository repository) {
        this.repository = repository;
    }

    public List<Event> execute(Actor actor, EventStatus status) {
        if (actor == null || !actor.isAdmin()) {
            throw new ForbiddenOperationException("Only administrators can list the moderation queue");
        }
        return repository.findByStatus(status);
    }
}

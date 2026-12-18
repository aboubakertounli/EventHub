package ma.inpt.eventhub.catalog.application.usecase;

import ma.inpt.eventhub.catalog.application.Actor;
import ma.inpt.eventhub.catalog.application.ForbiddenOperationException;
import ma.inpt.eventhub.catalog.application.port.EventRepository;
import ma.inpt.eventhub.catalog.domain.Event;

import java.util.List;

/** Lists every event owned by the authenticated organizer, including drafts and unpublished states. */
public class ListOrganizerEvents {

    private final EventRepository repository;

    public ListOrganizerEvents(EventRepository repository) {
        this.repository = repository;
    }

    public List<Event> execute(Actor actor) {
        if (actor == null || !actor.isOrganizer()) {
            throw new ForbiddenOperationException("Only organizers can list their events");
        }
        return repository.findByOrganizerId(actor.id());
    }
}

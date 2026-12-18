package ma.inpt.eventhub.catalog.application.usecase;

import ma.inpt.eventhub.catalog.application.Actor;
import ma.inpt.eventhub.catalog.application.EventNotFoundException;
import ma.inpt.eventhub.catalog.application.ForbiddenOperationException;
import ma.inpt.eventhub.catalog.application.port.ClockPort;
import ma.inpt.eventhub.catalog.application.port.EventPublisher;
import ma.inpt.eventhub.catalog.application.port.EventRepository;
import ma.inpt.eventhub.catalog.application.port.TransactionPort;
import ma.inpt.eventhub.catalog.domain.Event;
import ma.inpt.eventhub.catalog.domain.EventStatus;

import java.util.UUID;

/**
 * Admin moderation decision.
 * <ul>
 *   <li>APPROVE: SUBMITTED/SUSPENDED -> PUBLISHED, announcing {@code EventPublished} on first publication.</li>
 *   <li>SUSPEND: SUBMITTED/PUBLISHED -> SUSPENDED.</li>
 *   <li>REMOVE: an event that never left the catalog (SUBMITTED/SUSPENDED, never published) is deleted. Anything
 *       else is not deletable because the catalog cannot know whether bookings exist, so removal falls back to
 *       the cancel path (and announces {@code EventCancelled} when it had been published).</li>
 * </ul>
 */
public class DecideEvent {

    public enum Decision { APPROVE, SUSPEND, REMOVE }

    public enum Outcome { APPROVED, SUSPENDED, REMOVED, CANCELLED }

    public record Command(Actor actor, UUID eventId, Decision decision) {
    }

    /** {@code event} is null when the aggregate was deleted. */
    public record Result(UUID eventId, Outcome outcome, Event event) {
    }

    public static final String REMOVED_REASON = "Removed by administrator";

    private final EventRepository repository;
    private final EventPublisher publisher;
    private final ClockPort clock;
    private final TransactionPort tx;
    private final CancelEvent cancelEvent;

    public DecideEvent(EventRepository repository, EventPublisher publisher, ClockPort clock, TransactionPort tx,
                       CancelEvent cancelEvent) {
        this.repository = repository;
        this.publisher = publisher;
        this.clock = clock;
        this.tx = tx;
        this.cancelEvent = cancelEvent;
    }

    public Result execute(Command command) {
        if (!command.actor().isAdmin()) {
            throw new ForbiddenOperationException("Only admins can decide on events");
        }
        return tx.execute(() -> {
            Event event = repository.findById(command.eventId())
                    .orElseThrow(() -> new EventNotFoundException(command.eventId()));
            return switch (command.decision()) {
                case APPROVE -> approve(event);
                case SUSPEND -> suspend(event);
                case REMOVE -> remove(event);
            };
        });
    }

    private Result approve(Event event) {
        event.approve(clock.now());
        event.pullDomainEvents().forEach(publisher::publish);
        Event saved = repository.save(event);
        return new Result(saved.id(), Outcome.APPROVED, saved);
    }

    private Result suspend(Event event) {
        event.suspend();
        Event saved = repository.save(event);
        return new Result(saved.id(), Outcome.SUSPENDED, saved);
    }

    private Result remove(Event event) {
        if (event.isRemovable()) {
            repository.delete(event.id());
            return new Result(event.id(), Outcome.REMOVED, null);
        }
        if (event.status() == EventStatus.DRAFT) {
            // let the domain explain why (drafts belong to the organizer)
            event.ensureRemovable();
        }
        Event cancelled = cancelEvent.cancel(event, REMOVED_REASON, false);
        return new Result(cancelled.id(), Outcome.CANCELLED, cancelled);
    }
}
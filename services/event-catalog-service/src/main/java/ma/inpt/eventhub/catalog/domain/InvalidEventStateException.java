package ma.inpt.eventhub.catalog.domain;

/** The requested operation is not allowed in the event's current status. */
public class InvalidEventStateException extends DomainException {

    private final EventStatus current;

    public InvalidEventStateException(EventStatus current, String message) {
        super(message);
        this.current = current;
    }

    public EventStatus current() {
        return current;
    }
}

package ma.inpt.eventhub.catalog.domain;

/** The event (or one of its ticket types) violates a data invariant. */
public class InvalidEventException extends DomainException {

    public InvalidEventException(String message) {
        super(message);
    }
}

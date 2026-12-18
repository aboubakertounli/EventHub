package ma.inpt.eventhub.catalog.application;

import java.util.UUID;

/** The aggregate was modified by someone else between load and save. */
public class ConcurrentModificationException extends ApplicationException {

    public ConcurrentModificationException(String message) {
        super(message);
    }

    public ConcurrentModificationException(UUID id) {
        super("Concurrent modification for event " + id);
    }
}

package ma.inpt.eventhub.catalog.application;

import java.util.UUID;

public class EventNotFoundException extends ApplicationException {

    public EventNotFoundException(UUID id) {
        super("Event " + id + " not found");
    }
}
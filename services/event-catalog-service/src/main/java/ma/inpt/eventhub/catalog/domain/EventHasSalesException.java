package ma.inpt.eventhub.catalog.domain;

import java.util.UUID;

/** An event with sales cannot be cancelled through the catalog alone. */
public class EventHasSalesException extends DomainException {

    public EventHasSalesException(UUID eventId) {
        super("Event " + eventId + " already has ticket sales and cannot be cancelled");
    }
}

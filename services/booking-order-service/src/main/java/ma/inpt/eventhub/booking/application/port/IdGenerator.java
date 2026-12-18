package ma.inpt.eventhub.booking.application.port;

import java.util.UUID;

/** Generates identifiers for events and orders. */
public interface IdGenerator {

    UUID newEventId();

    String newOrderId();
}

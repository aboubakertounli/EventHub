package ma.inpt.eventhub.booking.application.port;

import ma.inpt.eventhub.booking.domain.event.DomainEvent;

/** A single positioned row of the event journal. */
public record JournalEntry(long position, String streamId, long streamVersion, DomainEvent event) {
}

package ma.inpt.eventhub.booking.domain.event;

import java.time.Instant;
import java.util.UUID;

/** A successful payment was recorded; the order becomes FULFILLED. */
public record PaymentRecorded(
        UUID eventId,
        Instant occurredAt,
        String orderId,
        String ticketTypeId,
        int quantity,
        String providerRef,
        long amountCents,
        String currency) implements DomainEvent {

    public static final int SCHEMA_VERSION = 1;

    @Override
    public int schemaVersion() {
        return SCHEMA_VERSION;
    }
}

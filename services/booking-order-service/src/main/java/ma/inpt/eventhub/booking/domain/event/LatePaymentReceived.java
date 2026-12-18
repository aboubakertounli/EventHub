package ma.inpt.eventhub.booking.domain.event;

import java.time.Instant;
import java.util.UUID;

/**
 * A payment was captured <em>after</em> the order had already expired. The money must be
 * refunded; the order moves to REFUND_PENDING.
 */
public record LatePaymentReceived(
        UUID eventId,
        Instant occurredAt,
        String orderId,
        String providerRef,
        long amountCents,
        String currency) implements DomainEvent {

    public static final int SCHEMA_VERSION = 1;

    @Override
    public int schemaVersion() {
        return SCHEMA_VERSION;
    }
}

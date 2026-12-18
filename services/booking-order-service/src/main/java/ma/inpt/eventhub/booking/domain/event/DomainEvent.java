package ma.inpt.eventhub.booking.domain.event;

import java.time.Instant;
import java.util.UUID;

/**
 * Root of all booking domain events. Events are immutable facts that are appended to the
 * event journal and replayed to rebuild aggregates and read models.
 *
 * <p>{@link #eventId()} is the globally unique identifier of this event (maps to
 * {@code event_journal.event_id}); {@link #schemaVersion()} supports forward-compatible
 * evolution of the serialized payload.
 */
public sealed interface DomainEvent permits
        SeatsHeld,
        PaymentRequested,
        PaymentRecorded,
        PaymentDeclined,
        TicketsIssued,
        TicketCheckedIn,
        OrderExpired,
        RefundRequested,
        RefundRecorded,
        LatePaymentReceived,
        InventoryOpened,
        SeatsReleased {

    UUID eventId();

    Instant occurredAt();

    int schemaVersion();
}

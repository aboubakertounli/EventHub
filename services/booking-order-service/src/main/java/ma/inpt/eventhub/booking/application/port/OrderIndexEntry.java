package ma.inpt.eventhub.booking.application.port;

import java.time.Instant;

import ma.inpt.eventhub.booking.domain.model.OrderStatus;

/** Denormalized lookup row enabling cancellation (by catalog event) and expiry sweeps. */
public record OrderIndexEntry(
        String orderId,
        String catalogEventId,
        String ticketTypeId,
        int quantity,
        OrderStatus status,
        Instant heldUntil,
        String attendeeId) {
}

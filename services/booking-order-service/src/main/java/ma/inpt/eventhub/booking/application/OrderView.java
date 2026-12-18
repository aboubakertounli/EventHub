package ma.inpt.eventhub.booking.application;

import java.time.Instant;
import java.util.List;

import ma.inpt.eventhub.booking.domain.model.OrderStatus;

/** Read projection of an order for the GET endpoint. */
public record OrderView(
        String orderId,
        String attendeeId,
        String catalogEventId,
        String ticketTypeId,
        int quantity,
        long unitPriceCents,
        long totalCents,
        String currency,
        OrderStatus status,
        Instant heldUntil,
        List<String> ticketCodes) {
}

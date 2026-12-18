package ma.inpt.eventhub.booking.infrastructure.messaging.inbound;

import java.time.Instant;
import java.util.List;

/** Inbound integration message payloads consumed from the {@code eventhub.integration} exchange. */
public final class InboundMessages {

    private InboundMessages() {
    }

    public record EventPublished(
            String eventId,
            String catalogEventId,
            String organizerId,
            Instant startsAt,
            List<TicketType> ticketTypes) {
    }

    public record TicketType(
            String ticketTypeId,
            int capacity,
            long priceCents,
            String currency) {
    }

    public record EventCancelled(String eventId, String catalogEventId) {
    }

    public record PaymentCompleted(
            String orderId,
            String providerRef,
            long amountCents,
            String currency,
            String messageId) {
    }

    public record PaymentDeclined(
            String orderId,
            String reason,
            String messageId) {
    }

    public record PaymentUnavailable(
            String orderId,
            String messageId) {
    }

    public record RefundCompleted(
            String orderId,
            String providerRef,
            long amountCents,
            String currency,
            String messageId) {
    }
}

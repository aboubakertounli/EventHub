package ma.inpt.eventhub.booking.application.port.message;

import java.time.Instant;
import java.util.UUID;

import ma.inpt.eventhub.contracts.MessageTypes;

/** Contract envelope for {@code RequestRefund} (routing key {@code request.refund}). */
public record RequestRefundPayload(
        String messageType,
        int schemaVersion,
        UUID eventId,
        Instant occurredAt,
        String orderId,
        UUID paymentId,
        long amountCents,
        String currency,
        String reason) {

    public static RequestRefundPayload of(UUID eventId, Instant occurredAt, String orderId,
                                          UUID paymentId, long amountCents, String currency,
                                          String reason) {
        return new RequestRefundPayload(MessageTypes.REQUEST_REFUND, MessageTypes.SCHEMA_VERSION,
                eventId, occurredAt, orderId, paymentId, amountCents, currency, reason);
    }
}

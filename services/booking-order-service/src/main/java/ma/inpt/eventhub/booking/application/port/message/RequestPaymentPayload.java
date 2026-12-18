package ma.inpt.eventhub.booking.application.port.message;

import java.time.Instant;
import java.util.UUID;

import ma.inpt.eventhub.contracts.MessageTypes;

/** Contract envelope for {@code RequestPayment} (routing key {@code request.payment}). */
public record RequestPaymentPayload(
        String messageType,
        int schemaVersion,
        UUID eventId,
        Instant occurredAt,
        String orderId,
        String customerId,
        long amountCents,
        String currency,
        String idempotencyKey) {

    public static RequestPaymentPayload of(UUID eventId, Instant occurredAt, String orderId,
                                           String customerId, long amountCents, String currency,
                                           String idempotencyKey) {
        return new RequestPaymentPayload(MessageTypes.REQUEST_PAYMENT, MessageTypes.SCHEMA_VERSION,
                eventId, occurredAt, orderId, customerId, amountCents, currency, idempotencyKey);
    }
}

package ma.inpt.eventhub.payment.application.event;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import ma.inpt.eventhub.contracts.MessageTypes;
import ma.inpt.eventhub.payment.domain.AttemptKind;
import ma.inpt.eventhub.payment.domain.AttemptStatus;
import ma.inpt.eventhub.payment.domain.PaymentAttempt;

/**
 * Factory for the integration events published by the payment service. Field names follow the JSON schemas of the
 * {@code contracts} module; additional fields ({@code providerRef}, {@code requestEventId}) are allowed by them.
 */
public final class PaymentEvents {

    private PaymentEvents() {}

    /**
     * Builds the result event matching the final state of the attempt.
     *
     * @param requestEventId id of the inbound request this result answers
     * @throws IllegalArgumentException for outcomes with no message in the contracts (refund declined or
     *         unavailable)
     */
    public static OutboundEvent resultOf(UUID requestEventId, PaymentAttempt attempt, Instant now) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("orderId", attempt.orderId());
        p.put("paymentId", attempt.paymentId().toString());
        String type;
        if (attempt.kind() == AttemptKind.PAYMENT) {
            type = switch (attempt.status()) {
                case COMPLETED -> MessageTypes.PAYMENT_COMPLETED;
                case DECLINED -> MessageTypes.PAYMENT_DECLINED;
                case UNAVAILABLE -> MessageTypes.PAYMENT_UNAVAILABLE;
                case PENDING -> throw new IllegalStateException("Attempt " + attempt.id() + " is still pending");
            };
            if (attempt.status() == AttemptStatus.COMPLETED) {
                p.put("amountCents", attempt.amountCents());
                p.put("currency", attempt.currency());
                p.put("providerRef", attempt.providerRef());
            } else {
                p.put("reason", attempt.failureReason());
            }
        } else {
            if (attempt.status() != AttemptStatus.COMPLETED) {
                throw new IllegalArgumentException("No contract message for a " + attempt.status() + " refund");
            }
            type = MessageTypes.REFUND_COMPLETED;
            p.put("refundId", attempt.id().toString());
            p.put("amountCents", attempt.amountCents());
            p.put("currency", attempt.currency());
            p.put("providerRef", attempt.providerRef());
        }
        p.put("requestEventId", requestEventId.toString());
        return new OutboundEvent(type, derivedEventId(requestEventId, type), now, p);
    }

    /**
     * Deterministic id: re-handling the same request always yields the same result event id, so downstream
     * idempotent consumers can drop duplicates.
     */
    static UUID derivedEventId(UUID requestEventId, String resultType) {
        return UUID.nameUUIDFromBytes((requestEventId + ":" + resultType).getBytes(StandardCharsets.UTF_8));
    }
}
package ma.inpt.eventhub.payment.infrastructure.messaging;

import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import ma.inpt.eventhub.payment.application.port.in.RequestPaymentUseCase.RequestPaymentCommand;
import ma.inpt.eventhub.payment.application.port.in.RequestRefundUseCase.RequestRefundCommand;

/** Payload of the messages consumed by the payment service (envelope fields are read by IncomingMessage). */
final class InboundMessages {

    private InboundMessages() {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record RequestPaymentMessage(String orderId, String customerId, Long amountCents, String currency,
                                 String idempotencyKey) {

        RequestPaymentCommand toCommand(UUID eventId) {
            if (orderId == null || orderId.isBlank()) {
                throw new MalformedMessageException("RequestPayment without orderId");
            }
            if (amountCents == null || amountCents <= 0) {
                throw new MalformedMessageException("RequestPayment with invalid amountCents");
            }
            if (currency == null || !currency.matches("[A-Za-z]{3}")) {
                throw new MalformedMessageException("RequestPayment with invalid currency");
            }
            // The contract requires an idempotencyKey; fall back to the (stable) message id if it is missing.
            String key = idempotencyKey == null || idempotencyKey.isBlank() ? eventId.toString() : idempotencyKey;
            return new RequestPaymentCommand(eventId, orderId, customerId, amountCents, currency, key);
        }
    }

    /** {@code paymentId} is required by the contract; when a producer omits it the order's payment is used. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record RequestRefundMessage(String orderId, UUID paymentId, Long amountCents, String currency, String reason) {

        RequestRefundCommand toCommand(UUID eventId) {
            if (orderId == null || orderId.isBlank()) {
                throw new MalformedMessageException("RequestRefund without orderId");
            }
            if (amountCents == null || amountCents <= 0) {
                throw new MalformedMessageException("RequestRefund with invalid amountCents");
            }
            if (currency == null || !currency.matches("[A-Za-z]{3}")) {
                throw new MalformedMessageException("RequestRefund with invalid currency");
            }
            return new RequestRefundCommand(eventId, orderId, paymentId, amountCents, currency, reason);
        }
    }
}
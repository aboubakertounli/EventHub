package ma.inpt.eventhub.payment.application.port.in;

import java.util.UUID;

/** Handles a RequestRefund message. */
public interface RequestRefundUseCase {

    /**
     * @throws ma.inpt.eventhub.payment.application.UnprocessableRequestException when the request can never
     *         succeed (unknown payment, amount above the payment...): the message must not be retried
     * @throws ma.inpt.eventhub.payment.application.ProviderUnavailableException when the provider could not be
     *         reached: the message may be retried, the attempt stays pending
     */
    void handle(RequestRefundCommand command);

    /** @param paymentId the payment to refund; when null the completed payment of the order is used */
    record RequestRefundCommand(UUID eventId, String orderId, UUID paymentId, long amountCents, String currency,
                                String reason) {}
}
package ma.inpt.eventhub.payment.application.port.in;

import java.util.UUID;

/** Handles a RequestPayment message. */
public interface RequestPaymentUseCase {

    void handle(RequestPaymentCommand command);

    /** @param idempotencyKey supplied by the caller; forwarded to the provider so it debits at most once */
    record RequestPaymentCommand(UUID eventId, String orderId, String customerId, long amountCents,
                                 String currency, String idempotencyKey) {}
}
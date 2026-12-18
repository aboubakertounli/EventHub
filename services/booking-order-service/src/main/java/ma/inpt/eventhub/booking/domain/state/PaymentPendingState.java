package ma.inpt.eventhub.booking.domain.state;

import ma.inpt.eventhub.booking.domain.model.OrderStatus;

/** Payment requested, awaiting a terminal payment result. */
public final class PaymentPendingState implements OrderState {

    @Override
    public OrderStatus status() {
        return OrderStatus.PAYMENT_PENDING;
    }

    @Override
    public OrderStatus paymentAccepted() {
        return OrderStatus.FULFILLED;
    }

    @Override
    public OrderStatus paymentDeclined() {
        return OrderStatus.FAILED;
    }
}

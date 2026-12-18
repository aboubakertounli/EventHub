package ma.inpt.eventhub.booking.domain.state;

import ma.inpt.eventhub.booking.domain.model.OrderStatus;

/** Refund requested, awaiting confirmation from the payment provider. */
public final class RefundPendingState implements OrderState {

    @Override
    public OrderStatus status() {
        return OrderStatus.REFUND_PENDING;
    }

    @Override
    public OrderStatus refundCompleted() {
        return OrderStatus.REFUNDED;
    }
}

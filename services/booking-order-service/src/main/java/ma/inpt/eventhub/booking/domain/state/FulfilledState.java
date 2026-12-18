package ma.inpt.eventhub.booking.domain.state;

import ma.inpt.eventhub.booking.domain.model.OrderStatus;

/** Payment captured and tickets issued; a refund may still be requested. */
public final class FulfilledState implements OrderState {

    @Override
    public OrderStatus status() {
        return OrderStatus.FULFILLED;
    }

    @Override
    public OrderStatus requestRefund() {
        return OrderStatus.REFUND_PENDING;
    }
}

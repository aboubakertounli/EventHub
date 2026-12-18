package ma.inpt.eventhub.booking.domain.state;

import ma.inpt.eventhub.booking.domain.model.OrderStatus;

/** Seats held, awaiting payment request. */
public final class HeldState implements OrderState {

    @Override
    public OrderStatus status() {
        return OrderStatus.HELD;
    }

    @Override
    public OrderStatus pay() {
        return OrderStatus.PAYMENT_PENDING;
    }

    @Override
    public OrderStatus expire() {
        return OrderStatus.EXPIRED;
    }
}

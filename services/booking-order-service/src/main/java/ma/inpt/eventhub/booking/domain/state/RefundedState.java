package ma.inpt.eventhub.booking.domain.state;

import ma.inpt.eventhub.booking.domain.model.OrderStatus;

/** Terminal state: refund completed. */
public final class RefundedState implements OrderState {

    @Override
    public OrderStatus status() {
        return OrderStatus.REFUNDED;
    }
}

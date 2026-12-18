package ma.inpt.eventhub.booking.domain.state;

import ma.inpt.eventhub.booking.domain.model.OrderStatus;

/** Terminal state: payment declined, seats released. */
public final class FailedState implements OrderState {

    @Override
    public OrderStatus status() {
        return OrderStatus.FAILED;
    }
}

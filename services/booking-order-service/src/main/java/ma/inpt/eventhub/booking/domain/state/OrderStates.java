package ma.inpt.eventhub.booking.domain.state;

import java.util.EnumMap;
import java.util.Map;

import ma.inpt.eventhub.booking.domain.model.OrderStatus;

/** Registry resolving an {@link OrderStatus} to its {@link OrderState} implementation. */
public final class OrderStates {

    private static final Map<OrderStatus, OrderState> STATES = new EnumMap<>(OrderStatus.class);

    static {
        STATES.put(OrderStatus.HELD, new HeldState());
        STATES.put(OrderStatus.PAYMENT_PENDING, new PaymentPendingState());
        STATES.put(OrderStatus.FULFILLED, new FulfilledState());
        STATES.put(OrderStatus.FAILED, new FailedState());
        STATES.put(OrderStatus.EXPIRED, new ExpiredState());
        STATES.put(OrderStatus.REFUND_PENDING, new RefundPendingState());
        STATES.put(OrderStatus.REFUNDED, new RefundedState());
    }

    private OrderStates() {
    }

    public static OrderState of(OrderStatus status) {
        OrderState state = STATES.get(status);
        if (state == null) {
            throw new IllegalArgumentException("No state registered for status " + status);
        }
        return state;
    }
}

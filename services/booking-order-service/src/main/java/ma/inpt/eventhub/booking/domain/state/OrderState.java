package ma.inpt.eventhub.booking.domain.state;

import ma.inpt.eventhub.booking.domain.exception.IllegalStateTransitionException;
import ma.inpt.eventhub.booking.domain.model.OrderStatus;

/**
 * State pattern for the order lifecycle. Every command returns the resulting
 * {@link OrderStatus}; illegal transitions throw {@link IllegalStateTransitionException}.
 */
public interface OrderState {

    OrderStatus status();

    default OrderStatus pay() {
        throw illegal("pay");
    }

    default OrderStatus paymentAccepted() {
        throw illegal("paymentAccepted");
    }

    default OrderStatus paymentDeclined() {
        throw illegal("paymentDeclined");
    }

    default OrderStatus expire() {
        throw illegal("expire");
    }

    default OrderStatus requestRefund() {
        throw illegal("requestRefund");
    }

    default OrderStatus refundCompleted() {
        throw illegal("refundCompleted");
    }

    default IllegalStateTransitionException illegal(String operation) {
        return new IllegalStateTransitionException(status(), operation);
    }
}

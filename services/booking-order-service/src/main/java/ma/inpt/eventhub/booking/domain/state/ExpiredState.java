package ma.inpt.eventhub.booking.domain.state;

import ma.inpt.eventhub.booking.domain.model.OrderStatus;

/**
 * Terminal for the happy path, but a late payment may still arrive. If payment is captured
 * after expiry the money must be refunded, so {@link #paymentAccepted()} moves to REFUND_PENDING.
 */
public final class ExpiredState implements OrderState {

    @Override
    public OrderStatus status() {
        return OrderStatus.EXPIRED;
    }

    @Override
    public OrderStatus paymentAccepted() {
        return OrderStatus.REFUND_PENDING;
    }
}

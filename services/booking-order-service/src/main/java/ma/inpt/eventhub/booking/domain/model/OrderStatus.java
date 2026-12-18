package ma.inpt.eventhub.booking.domain.model;

/**
 * Lifecycle states of a booking order aggregate.
 */
public enum OrderStatus {
    HELD,
    PAYMENT_PENDING,
    FULFILLED,
    FAILED,
    EXPIRED,
    REFUND_PENDING,
    REFUNDED
}

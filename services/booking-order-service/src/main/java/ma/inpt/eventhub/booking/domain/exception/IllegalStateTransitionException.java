package ma.inpt.eventhub.booking.domain.exception;

import ma.inpt.eventhub.booking.domain.model.OrderStatus;

/**
 * Thrown when a command is issued against an order in a state that does not permit it.
 */
public class IllegalStateTransitionException extends RuntimeException {

    private final OrderStatus from;
    private final String operation;

    public IllegalStateTransitionException(OrderStatus from, String operation) {
        super("Illegal transition: cannot '" + operation + "' while in state " + from);
        this.from = from;
        this.operation = operation;
    }

    public OrderStatus from() {
        return from;
    }

    public String operation() {
        return operation;
    }
}

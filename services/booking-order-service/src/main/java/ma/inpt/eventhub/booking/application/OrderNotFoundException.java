package ma.inpt.eventhub.booking.application;

/** Raised when an order stream cannot be found. */
public class OrderNotFoundException extends RuntimeException {

    public OrderNotFoundException(String orderId) {
        super("Order not found: " + orderId);
    }
}

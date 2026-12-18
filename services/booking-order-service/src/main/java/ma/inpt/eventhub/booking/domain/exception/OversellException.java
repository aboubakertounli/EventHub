package ma.inpt.eventhub.booking.domain.exception;

/**
 * Thrown when a hold/confirm would exceed available capacity (oversell).
 */
public class OversellException extends RuntimeException {

    private final int capacity;
    private final int held;
    private final int sold;
    private final int requested;

    public OversellException(int capacity, int held, int sold, int requested) {
        super("Oversell rejected: capacity=" + capacity + " held=" + held
                + " sold=" + sold + " requested=" + requested);
        this.capacity = capacity;
        this.held = held;
        this.sold = sold;
        this.requested = requested;
    }

    public int capacity() {
        return capacity;
    }

    public int held() {
        return held;
    }

    public int sold() {
        return sold;
    }

    public int requested() {
        return requested;
    }
}

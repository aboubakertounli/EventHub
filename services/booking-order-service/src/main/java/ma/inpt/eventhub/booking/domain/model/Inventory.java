package ma.inpt.eventhub.booking.domain.model;

import ma.inpt.eventhub.booking.domain.exception.OversellException;

/**
 * Immutable inventory position for a single ticket type.
 * Invariant: {@code held + sold <= capacity} (the system cannot oversell).
 */
public record Inventory(int capacity, int held, int sold) {

    public Inventory {
        if (capacity < 0 || held < 0 || sold < 0) {
            throw new IllegalArgumentException(
                    "inventory values cannot be negative: capacity=" + capacity
                            + " held=" + held + " sold=" + sold);
        }
        if (held + sold > capacity) {
            throw new OversellException(capacity, held, sold, 0);
        }
    }

    public static Inventory opened(int capacity) {
        return new Inventory(capacity, 0, 0);
    }

    public int available() {
        return capacity - held - sold;
    }

    /** Place a hold for {@code quantity} seats, rejecting any oversell. */
    public Inventory hold(int quantity) {
        requirePositive(quantity);
        if (held + sold + quantity > capacity) {
            throw new OversellException(capacity, held, sold, quantity);
        }
        return new Inventory(capacity, held + quantity, sold);
    }

    /** Release a previously-held (but not sold) quantity back to availability. */
    public Inventory release(int quantity) {
        requirePositive(quantity);
        if (quantity > held) {
            throw new IllegalArgumentException(
                    "cannot release " + quantity + " seats, only " + held + " held");
        }
        return new Inventory(capacity, held - quantity, sold);
    }

    /** Convert a held quantity into a sold quantity (payment captured). */
    public Inventory confirm(int quantity) {
        requirePositive(quantity);
        if (quantity > held) {
            throw new IllegalArgumentException(
                    "cannot confirm " + quantity + " seats, only " + held + " held");
        }
        return new Inventory(capacity, held - quantity, sold + quantity);
    }

    private static void requirePositive(int quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive: " + quantity);
        }
    }
}

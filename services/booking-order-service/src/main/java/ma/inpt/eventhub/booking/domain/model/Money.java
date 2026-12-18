package ma.inpt.eventhub.booking.domain.model;

import java.util.Objects;

/**
 * Immutable monetary value stored as integer minor units (cents).
 * The booking domain works exclusively in Moroccan Dirham (MAD).
 */
public record Money(long cents, String currency) {

    public static final String MAD = "MAD";

    public Money {
        Objects.requireNonNull(currency, "currency");
        if (currency.isBlank()) {
            throw new IllegalArgumentException("currency must not be blank");
        }
        if (cents < 0) {
            throw new IllegalArgumentException("money cannot be negative: " + cents);
        }
    }

    public static Money mad(long cents) {
        return new Money(cents, MAD);
    }

    public static Money zero(String currency) {
        return new Money(0L, currency);
    }

    public static Money zeroMad() {
        return new Money(0L, MAD);
    }

    public Money times(long quantity) {
        if (quantity < 0) {
            throw new IllegalArgumentException("quantity cannot be negative: " + quantity);
        }
        return new Money(Math.multiplyExact(cents, quantity), currency);
    }

    public Money plus(Money other) {
        requireSameCurrency(other);
        return new Money(Math.addExact(cents, other.cents), currency);
    }

    public Money minus(Money other) {
        requireSameCurrency(other);
        return new Money(Math.subtractExact(cents, other.cents), currency);
    }

    public boolean isZero() {
        return cents == 0L;
    }

    public boolean isGreaterThanOrEqual(Money other) {
        requireSameCurrency(other);
        return cents >= other.cents;
    }

    private void requireSameCurrency(Money other) {
        Objects.requireNonNull(other, "other");
        if (!currency.equals(other.currency)) {
            throw new IllegalArgumentException(
                    "currency mismatch: " + currency + " vs " + other.currency);
        }
    }
}

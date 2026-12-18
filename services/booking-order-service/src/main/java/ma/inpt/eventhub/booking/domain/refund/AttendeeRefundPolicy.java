package ma.inpt.eventhub.booking.domain.refund;

import java.time.Duration;
import java.time.Instant;

import ma.inpt.eventhub.booking.domain.model.Money;

/**
 * Attendee-initiated cancellation: full refund if requested at least 48 hours before the
 * event starts, otherwise nothing.
 */
public final class AttendeeRefundPolicy implements RefundPolicy {

    public static final Duration CUTOFF = Duration.ofHours(48);

    @Override
    public Money refundableAmount(Money paid, Instant now, Instant eventStartsAt) {
        Instant cutoff = eventStartsAt.minus(CUTOFF);
        if (now.isAfter(cutoff)) {
            return Money.zero(paid.currency());
        }
        return paid;
    }
}

package ma.inpt.eventhub.booking.domain.refund;

import java.time.Instant;

import ma.inpt.eventhub.booking.domain.model.Money;

/**
 * Strategy that computes how much of a paid amount is refundable given the moment of the
 * refund request relative to when the event starts.
 */
public interface RefundPolicy {

    Money refundableAmount(Money paid, Instant now, Instant eventStartsAt);
}

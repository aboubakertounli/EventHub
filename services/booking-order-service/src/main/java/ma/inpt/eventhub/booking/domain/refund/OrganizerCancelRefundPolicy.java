package ma.inpt.eventhub.booking.domain.refund;

import java.time.Instant;

import ma.inpt.eventhub.booking.domain.model.Money;

/**
 * Organizer-initiated cancellation: attendees are always fully refunded regardless of timing.
 */
public final class OrganizerCancelRefundPolicy implements RefundPolicy {

    @Override
    public Money refundableAmount(Money paid, Instant now, Instant eventStartsAt) {
        return paid;
    }
}

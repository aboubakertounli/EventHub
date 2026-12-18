package ma.inpt.eventhub.booking.application;

/** Outcome of a hold attempt. */
public record HoldResult(boolean accepted, String orderId, String rejectionReason) {

    public static HoldResult accepted(String orderId) {
        return new HoldResult(true, orderId, null);
    }

    public static HoldResult rejected(String reason) {
        return new HoldResult(false, null, reason);
    }
}

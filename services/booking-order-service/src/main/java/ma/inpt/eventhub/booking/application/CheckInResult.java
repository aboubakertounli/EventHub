package ma.inpt.eventhub.booking.application;

/** Outcome of a check-in attempt. */
public record CheckInResult(boolean accepted, String ticketCode, String reason) {

    public static CheckInResult ok(String ticketCode) {
        return new CheckInResult(true, ticketCode, null);
    }

    public static CheckInResult rejected(String ticketCode, String reason) {
        return new CheckInResult(false, ticketCode, reason);
    }
}

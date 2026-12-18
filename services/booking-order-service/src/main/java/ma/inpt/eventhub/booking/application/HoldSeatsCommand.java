package ma.inpt.eventhub.booking.application;

/** Command to hold seats for an attendee. */
public record HoldSeatsCommand(
        String attendeeId,
        String catalogEventId,
        String ticketTypeId,
        int quantity) {
}

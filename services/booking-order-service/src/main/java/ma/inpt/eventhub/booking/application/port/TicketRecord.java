package ma.inpt.eventhub.booking.application.port;

/** Lookup row mapping a ticket code to its order / event, plus check-in state. */
public record TicketRecord(
        String ticketCode,
        String orderId,
        String catalogEventId,
        String ticketTypeId,
        String attendeeId,
        boolean checkedIn) {
}

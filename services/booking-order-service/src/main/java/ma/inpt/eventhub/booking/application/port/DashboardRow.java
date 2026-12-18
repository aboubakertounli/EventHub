package ma.inpt.eventhub.booking.application.port;

/** A row of the CQRS organizer dashboard read model. */
public record DashboardRow(
        String ticketTypeId,
        String catalogEventId,
        int capacity,
        int held,
        int sold,
        long revenueCents) {
}

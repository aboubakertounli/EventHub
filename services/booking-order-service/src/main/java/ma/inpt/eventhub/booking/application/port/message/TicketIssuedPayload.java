package ma.inpt.eventhub.booking.application.port.message;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import ma.inpt.eventhub.contracts.MessageTypes;

/** Contract envelope for {@code TicketsIssued} (routing key {@code ticket.issued}). */
public record TicketIssuedPayload(
        String messageType,
        int schemaVersion,
        UUID eventId,
        Instant occurredAt,
        String orderId,
        String catalogEventId,
        String customerId,
        String attendeeId,
        String ticketTypeId,
        List<String> ticketCodes,
        List<Ticket> tickets) {

    public record Ticket(String ticketId, String ticketTypeId, String qrObjectKey, String code) {
    }

    public static TicketIssuedPayload of(UUID eventId, Instant occurredAt, String orderId,
                                         String catalogEventId, String ticketTypeId, String attendeeId,
                                         List<String> ticketCodes) {
        List<Ticket> tickets = ticketCodes.stream()
                .map(code -> new Ticket(code, ticketTypeId, "tickets/" + code + ".png", code))
                .toList();
        return new TicketIssuedPayload(MessageTypes.TICKETS_ISSUED, MessageTypes.SCHEMA_VERSION,
                eventId, occurredAt, orderId, catalogEventId, attendeeId, attendeeId, ticketTypeId,
                ticketCodes, tickets);
    }
}

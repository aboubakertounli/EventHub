package ma.inpt.eventhub.notification.infrastructure.messaging;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import ma.inpt.eventhub.notification.application.port.in.IngestNotificationEventsUseCase.EventCancelledCommand;
import ma.inpt.eventhub.notification.application.port.in.IngestNotificationEventsUseCase.ReminderDueCommand;
import ma.inpt.eventhub.notification.application.port.in.IngestNotificationEventsUseCase.TicketsIssuedCommand;

/**
 * Payload of the consumed messages (envelope fields are read by {@link IncomingMessage}). Unknown fields are
 * ignored. {@code attendeeId} and {@code ticketCodes} are accepted as aliases of {@code customerId} and
 * {@code tickets[]} for producers still using the booking domain vocabulary.
 */
final class InboundMessages {

    private InboundMessages() {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record TicketsIssuedMessage(String orderId, String catalogEventId, String customerId, String attendeeId,
                                String customerEmail, List<Ticket> tickets, List<String> ticketCodes) {

        @JsonIgnoreProperties(ignoreUnknown = true)
        record Ticket(String ticketId, String qrObjectKey) {}

        TicketsIssuedCommand toCommand(UUID eventId) {
            require(orderId, "orderId", "TicketsIssued");
            require(catalogEventId, "catalogEventId", "TicketsIssued");
            String customer = firstNonBlank(customerId, attendeeId);
            require(customer, "customerId", "TicketsIssued");
            List<Ticket> list = tickets == null ? List.of() : tickets;
            List<String> keys = new java.util.ArrayList<>(list.stream().map(Ticket::qrObjectKey)
                    .filter(k -> k != null && !k.isBlank()).toList());
            int count = list.size();
            if (list.isEmpty() && ticketCodes != null) {
                count = ticketCodes.size();
                ticketCodes.forEach(code -> keys.add("tickets/" + code + ".png"));
            }
            return new TicketsIssuedCommand(eventId, orderId, catalogEventId, customer, customerEmail, count, keys);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ReminderDueMessage(String orderId, String catalogEventId, String customerId, String attendeeId,
                              String customerEmail, Instant startsAt, Instant remindAt) {

        ReminderDueCommand toCommand(UUID eventId) {
            require(orderId, "orderId", "ReminderDue");
            require(catalogEventId, "catalogEventId", "ReminderDue");
            String customer = firstNonBlank(customerId, attendeeId);
            require(customer, "customerId", "ReminderDue");
            if (startsAt == null || remindAt == null) {
                throw new MalformedMessageException("ReminderDue without startsAt/remindAt");
            }
            return new ReminderDueCommand(eventId, orderId, catalogEventId, customer, customerEmail, startsAt,
                    remindAt);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record EventCancelledMessage(String catalogEventId, String title, String reason, Instant cancelledAt) {

        EventCancelledCommand toCommand(UUID eventId) {
            require(catalogEventId, "catalogEventId", "EventCancelled");
            return new EventCancelledCommand(eventId, catalogEventId, title, reason, cancelledAt);
        }
    }

    private static String firstNonBlank(String a, String b) {
        return a != null && !a.isBlank() ? a : b;
    }

    private static void require(String value, String field, String type) {
        if (value == null || value.isBlank()) {
            throw new MalformedMessageException(type + " without " + field);
        }
    }
}
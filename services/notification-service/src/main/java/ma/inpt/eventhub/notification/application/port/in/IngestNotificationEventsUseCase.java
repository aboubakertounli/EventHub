package ma.inpt.eventhub.notification.application.port.in;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Turns integration events into notifications waiting for delivery. All operations are idempotent per eventId. */
public interface IngestNotificationEventsUseCase {

    void handle(TicketsIssuedCommand command);

    void handle(ReminderDueCommand command);

    void handle(EventCancelledCommand command);

    /**
     * @param customerEmail optional; when absent the customer id is used as the provider recipient
     * @param qrObjectKeys  object keys of the QR images in the tickets bucket (may be empty)
     */
    record TicketsIssuedCommand(UUID eventId, String orderId, String catalogEventId, String customerId,
                                String customerEmail, int ticketCount, List<String> qrObjectKeys) {}

    record ReminderDueCommand(UUID eventId, String orderId, String catalogEventId, String customerId,
                              String customerEmail, Instant startsAt, Instant remindAt) {}

    /** @param title optional event title for the message body */
    record EventCancelledCommand(UUID eventId, String catalogEventId, String title, String reason,
                                 Instant cancelledAt) {}
}
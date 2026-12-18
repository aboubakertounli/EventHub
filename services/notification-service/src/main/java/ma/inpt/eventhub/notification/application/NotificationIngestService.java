package ma.inpt.eventhub.notification.application;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import ma.inpt.eventhub.contracts.MessageTypes;
import ma.inpt.eventhub.notification.application.port.in.IngestNotificationEventsUseCase;
import ma.inpt.eventhub.notification.application.port.out.NotificationRepository;
import ma.inpt.eventhub.notification.application.port.out.ProcessedEventsPort;
import ma.inpt.eventhub.notification.application.port.out.TicketHolderRepository;
import ma.inpt.eventhub.notification.application.port.out.TicketHolderRepository.Holder;
import ma.inpt.eventhub.notification.application.port.out.UnitOfWork;
import ma.inpt.eventhub.notification.domain.Notification;
import ma.inpt.eventhub.notification.domain.NotificationKind;

/**
 * Idempotent consumer: every event is handled in one transaction that records the event id and creates the
 * notification rows. Delivery itself happens later in {@link NotificationDispatchService}, so a slow or failing
 * provider never blocks the message consumers.
 */
public class NotificationIngestService implements IngestNotificationEventsUseCase {

    private static final Logger log = LoggerFactory.getLogger(NotificationIngestService.class);

    private final NotificationRepository notifications;
    private final TicketHolderRepository holders;
    private final ProcessedEventsPort processedEvents;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public NotificationIngestService(NotificationRepository notifications, TicketHolderRepository holders,
                                     ProcessedEventsPort processedEvents, UnitOfWork unitOfWork, Clock clock) {
        this.notifications = notifications;
        this.holders = holders;
        this.processedEvents = processedEvents;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    @Override
    public void handle(TicketsIssuedCommand command) {
        unitOfWork.run(() -> {
            if (!processedEvents.markProcessed(command.eventId(), MessageTypes.TICKETS_ISSUED)) {
                log.info("TicketsIssued {} already processed", command.eventId());
                return;
            }
            String recipient = recipientOf(command.customerEmail(), command.customerId());
            holders.register(command.catalogEventId(), new Holder(command.orderId(), command.customerId(), recipient));

            Map<String, Object> payload = payload(
                    "orderId", command.orderId(),
                    "catalogEventId", command.catalogEventId(),
                    "customerId", command.customerId(),
                    "ticketCount", command.ticketCount(),
                    "qrObjectKeys", command.qrObjectKeys());
            enqueue(command.eventId(), MessageTypes.TICKETS_ISSUED, NotificationKind.TICKETS_ISSUED, recipient,
                    payload);
        });
    }

    @Override
    public void handle(ReminderDueCommand command) {
        unitOfWork.run(() -> {
            if (!processedEvents.markProcessed(command.eventId(), MessageTypes.REMINDER_DUE)) {
                log.info("ReminderDue {} already processed", command.eventId());
                return;
            }
            String recipient = recipientOf(command.customerEmail(), command.customerId());
            Map<String, Object> payload = payload(
                    "orderId", command.orderId(),
                    "catalogEventId", command.catalogEventId(),
                    "customerId", command.customerId(),
                    "startsAt", command.startsAt().toString(),
                    "remindAt", command.remindAt().toString());
            enqueue(command.eventId(), MessageTypes.REMINDER_DUE, NotificationKind.EVENT_REMINDER, recipient,
                    payload);
        });
    }

    @Override
    public void handle(EventCancelledCommand command) {
        unitOfWork.run(() -> {
            if (!processedEvents.markProcessed(command.eventId(), MessageTypes.EVENT_CANCELLED)) {
                log.info("EventCancelled {} already processed", command.eventId());
                return;
            }
            List<Holder> attendees = holders.findByCatalogEvent(command.catalogEventId());
            if (attendees.isEmpty()) {
                log.info("Event {} cancelled but nobody holds tickets, nothing to notify", command.catalogEventId());
                return;
            }
            for (Holder attendee : attendees) {
                Map<String, Object> payload = payload(
                        "catalogEventId", command.catalogEventId(),
                        "title", command.title(),
                        "reason", command.reason(),
                        "cancelledAt", command.cancelledAt() == null ? null : command.cancelledAt().toString(),
                        "orderId", attendee.orderId(),
                        "customerId", attendee.customerId());
                enqueue(command.eventId(), MessageTypes.EVENT_CANCELLED, NotificationKind.EVENT_CANCELLED,
                        attendee.recipient(), payload);
            }
            log.info("Event {} cancelled: {} notification(s) queued", command.catalogEventId(), attendees.size());
        });
    }

    private void enqueue(UUID sourceEventId, String sourceType, NotificationKind kind, String recipient,
                         Map<String, Object> payload) {
        Instant now = clock.instant();
        boolean created = notifications.insertIfAbsent(
                Notification.create(sourceEventId, sourceType, kind, recipient, payload, now));
        if (!created) {
            log.info("Notification for event {} and recipient {} already exists", sourceEventId, recipient);
        }
    }

    private static String recipientOf(String email, String customerId) {
        if (email != null && !email.isBlank()) {
            return email;
        }
        if (customerId == null || customerId.isBlank()) {
            throw new IllegalArgumentException("neither customerEmail nor customerId is available");
        }
        return customerId;
    }

    /** Builds an ordered map from alternating key/value arguments, skipping null values. */
    private static Map<String, Object> payload(Object... keyValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            if (keyValues[i + 1] != null) {
                map.put((String) keyValues[i], keyValues[i + 1]);
            }
        }
        return map;
    }
}
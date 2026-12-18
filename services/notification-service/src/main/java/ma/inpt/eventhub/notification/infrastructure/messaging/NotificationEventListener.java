package ma.inpt.eventhub.notification.infrastructure.messaging;

import java.io.IOException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.ObjectMapper;

import ma.inpt.eventhub.contracts.MessageTypes;
import ma.inpt.eventhub.notification.application.port.in.IngestNotificationEventsUseCase;
import ma.inpt.eventhub.notification.infrastructure.messaging.InboundMessages.EventCancelledMessage;
import ma.inpt.eventhub.notification.infrastructure.messaging.InboundMessages.ReminderDueMessage;
import ma.inpt.eventhub.notification.infrastructure.messaging.InboundMessages.TicketsIssuedMessage;

/**
 * Inbound adapter: RabbitMQ -> use case. Malformed messages are dead-lettered immediately; other failures are
 * retried by the listener container, then dead-lettered.
 */
@Component
public class NotificationEventListener {

    private static final Logger log = LoggerFactory.getLogger(NotificationEventListener.class);

    private final ObjectMapper objectMapper;
    private final IngestNotificationEventsUseCase ingest;

    public NotificationEventListener(ObjectMapper objectMapper, IngestNotificationEventsUseCase ingest) {
        this.objectMapper = objectMapper;
        this.ingest = ingest;
    }

    @RabbitListener(queues = "${eventhub.messaging.queue:notification-service.events}")
    public void onMessage(Message message) {
        IncomingMessage incoming = IncomingMessage.parse(message, objectMapper);
        try {
            switch (incoming.type()) {
                case MessageTypes.TICKETS_ISSUED -> ingest.handle(
                        objectMapper.treeToValue(incoming.body(), TicketsIssuedMessage.class)
                                .toCommand(incoming.eventId()));
                case MessageTypes.REMINDER_DUE -> ingest.handle(
                        objectMapper.treeToValue(incoming.body(), ReminderDueMessage.class)
                                .toCommand(incoming.eventId()));
                case MessageTypes.EVENT_CANCELLED -> ingest.handle(
                        objectMapper.treeToValue(incoming.body(), EventCancelledMessage.class)
                                .toCommand(incoming.eventId()));
                default -> throw new MalformedMessageException("Unsupported messageType " + incoming.type());
            }
        } catch (IOException e) {
            throw new MalformedMessageException("Cannot read " + incoming.type(), e);
        } catch (IllegalArgumentException e) {
            throw new MalformedMessageException("Invalid " + incoming.type() + ": " + e.getMessage(), e);
        }
        log.debug("Handled {} {}", incoming.type(), incoming.eventId());
    }
}
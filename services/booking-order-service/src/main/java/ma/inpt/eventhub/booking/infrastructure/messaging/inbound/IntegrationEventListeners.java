package ma.inpt.eventhub.booking.infrastructure.messaging.inbound;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import ma.inpt.eventhub.booking.application.BookingApplicationService;
import ma.inpt.eventhub.booking.application.OpenInventoryCommand;
import ma.inpt.eventhub.booking.infrastructure.messaging.RabbitConfig;

/**
 * RabbitMQ consumers. Every handler is idempotent: either the use case uses
 * {@code processed_events}, or the operation itself is naturally idempotent (open inventory).
 */
@Component
public class IntegrationEventListeners {

    private final BookingApplicationService booking;
    private final ObjectMapper mapper;

    public IntegrationEventListeners(BookingApplicationService booking, ObjectMapper mapper) {
        this.booking = booking;
        this.mapper = mapper;
    }

    @RabbitListener(queues = RabbitConfig.Q_EVENT_PUBLISHED)
    public void onEventPublished(Message message) {
        InboundMessages.EventPublished msg = parse(message, InboundMessages.EventPublished.class);
        List<OpenInventoryCommand.TicketType> types = msg.ticketTypes().stream()
                .map(t -> new OpenInventoryCommand.TicketType(t.ticketTypeId(), t.capacity(),
                        t.priceCents(), t.currency()))
                .collect(Collectors.toList());
        String catalogEventId = msg.catalogEventId() != null ? msg.catalogEventId() : msg.eventId();
        booking.openInventory(new OpenInventoryCommand(catalogEventId, msg.organizerId(),
                msg.startsAt(), types));
    }

    @RabbitListener(queues = RabbitConfig.Q_EVENT_CANCELLED)
    public void onEventCancelled(Message message) {
        InboundMessages.EventCancelled msg = parse(message, InboundMessages.EventCancelled.class);
        String catalogEventId = msg.catalogEventId() != null ? msg.catalogEventId() : msg.eventId();
        UUID id = idFor(message, "event.cancelled:" + catalogEventId);
        booking.cancelEventOrders(id, catalogEventId);
    }

    @RabbitListener(queues = RabbitConfig.Q_PAYMENT_COMPLETED)
    public void onPaymentCompleted(Message message) {
        InboundMessages.PaymentCompleted msg = parse(message, InboundMessages.PaymentCompleted.class);
        UUID id = idFor(message, "payment.completed:" + msg.orderId() + ":" + msg.providerRef());
        booking.applyPaymentCompleted(id, msg.orderId(), msg.providerRef(), msg.amountCents(),
                msg.currency());
    }

    @RabbitListener(queues = RabbitConfig.Q_PAYMENT_DECLINED)
    public void onPaymentDeclined(Message message) {
        InboundMessages.PaymentDeclined msg = parse(message, InboundMessages.PaymentDeclined.class);
        UUID id = idFor(message, "payment.declined:" + msg.orderId());
        booking.applyPaymentDeclined(id, msg.orderId(), msg.reason());
    }

    @RabbitListener(queues = RabbitConfig.Q_PAYMENT_UNAVAILABLE)
    public void onPaymentUnavailable(Message message) {
        InboundMessages.PaymentUnavailable msg =
                parse(message, InboundMessages.PaymentUnavailable.class);
        UUID id = idFor(message, "payment.unavailable:" + msg.orderId());
        booking.applyPaymentUnavailable(id, msg.orderId());
    }

    @RabbitListener(queues = RabbitConfig.Q_REFUND_COMPLETED)
    public void onRefundCompleted(Message message) {
        InboundMessages.RefundCompleted msg = parse(message, InboundMessages.RefundCompleted.class);
        UUID id = idFor(message, "refund.completed:" + msg.orderId() + ":" + msg.providerRef());
        booking.applyRefundCompleted(id, msg.orderId(), msg.providerRef(), msg.amountCents(),
                msg.currency());
    }

    private <T> T parse(Message message, Class<T> type) {
        try {
            return mapper.readValue(new String(message.getBody(), StandardCharsets.UTF_8), type);
        } catch (Exception e) {
            throw new IllegalArgumentException("Malformed " + type.getSimpleName() + " message", e);
        }
    }

    /** Idempotency id: prefer the AMQP message id, else derive deterministically from a seed. */
    private static UUID idFor(Message message, String seed) {
        String messageId = message.getMessageProperties() == null ? null
                : message.getMessageProperties().getMessageId();
        if (messageId != null && !messageId.isBlank()) {
            try {
                return UUID.fromString(messageId);
            } catch (IllegalArgumentException ignored) {
                return UUID.nameUUIDFromBytes(messageId.getBytes(StandardCharsets.UTF_8));
            }
        }
        return UUID.nameUUIDFromBytes(seed.getBytes(StandardCharsets.UTF_8));
    }
}

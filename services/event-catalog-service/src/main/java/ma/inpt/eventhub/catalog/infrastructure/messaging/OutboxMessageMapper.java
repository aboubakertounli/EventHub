package ma.inpt.eventhub.catalog.infrastructure.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import ma.inpt.eventhub.catalog.domain.DomainEvent;
import ma.inpt.eventhub.catalog.domain.TicketType;
import ma.inpt.eventhub.contracts.MessageTypes;

import java.util.UUID;

/** Translates domain events into the integration messages defined by the {@code contracts} schemas. */
public class OutboxMessageMapper {

    /** A message ready to be stored in the outbox. */
    public record OutboxMessage(UUID id, UUID aggregateId, String messageType, String routingKey, String payload) {
    }

    private final ObjectMapper objectMapper;

    public OutboxMessageMapper(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public OutboxMessage map(DomainEvent event) {
        UUID messageId = UUID.randomUUID();
        return switch (event) {
            case DomainEvent.Published published -> new OutboxMessage(messageId, published.eventId(),
                    MessageTypes.EVENT_PUBLISHED, MessageTypes.ROUTING_EVENT_PUBLISHED,
                    write(published(messageId, published)));
            case DomainEvent.Cancelled cancelled -> new OutboxMessage(messageId, cancelled.eventId(),
                    MessageTypes.EVENT_CANCELLED, MessageTypes.ROUTING_EVENT_CANCELLED,
                    write(cancelled(messageId, cancelled)));
        };
    }

    private ObjectNode envelope(String messageType, UUID messageId, java.time.Instant occurredAt) {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("messageType", messageType);
        node.put("schemaVersion", MessageTypes.SCHEMA_VERSION);
        node.put("eventId", messageId.toString());
        node.put("occurredAt", occurredAt.toString());
        return node;
    }

    private ObjectNode published(UUID messageId, DomainEvent.Published event) {
        ObjectNode node = envelope(MessageTypes.EVENT_PUBLISHED, messageId, event.occurredAt());
        node.put("catalogEventId", event.eventId().toString());
        node.put("organizerId", event.organizerId());
        node.put("title", event.title());
        node.put("venue", event.venue());
        node.put("city", event.city());
        node.put("category", event.category());
        node.put("startsAt", event.startsAt().toString());
        ArrayNode types = node.putArray("ticketTypes");
        for (TicketType ticketType : event.ticketTypes()) {
            ObjectNode t = types.addObject();
            t.put("ticketTypeId", ticketType.id().toString());
            t.put("name", ticketType.name());
            t.put("priceCents", ticketType.priceCents());
            t.put("currency", ticketType.currency());
            t.put("capacity", ticketType.capacity());
        }
        return node;
    }

    private ObjectNode cancelled(UUID messageId, DomainEvent.Cancelled event) {
        ObjectNode node = envelope(MessageTypes.EVENT_CANCELLED, messageId, event.occurredAt());
        node.put("catalogEventId", event.eventId().toString());
        node.put("reason", event.reason());
        node.put("cancelledAt", event.occurredAt().toString());
        return node;
    }

    private String write(ObjectNode node) {
        try {
            return objectMapper.writeValueAsString(node);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialize outbox payload", e);
        }
    }
}
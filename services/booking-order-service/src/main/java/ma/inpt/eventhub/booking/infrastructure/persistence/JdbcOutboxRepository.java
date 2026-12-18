package ma.inpt.eventhub.booking.infrastructure.persistence;

import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import ma.inpt.eventhub.booking.application.port.OutboxPort;

/**
 * Transactional outbox writer. Payloads must already carry the contract envelope fields
 * {@code messageType} and {@code eventId}; the relay publishes them as-is.
 */
@Repository
public class JdbcOutboxRepository implements OutboxPort {

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public JdbcOutboxRepository(JdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    @Override
    public void enqueue(String aggregateId, String routingKey, Object payload, String traceparent) {
        ObjectNode envelope = mapper.valueToTree(payload);
        String messageType = text(envelope, "messageType");
        String eventId = text(envelope, "eventId");
        if (messageType == null || eventId == null) {
            throw new IllegalArgumentException("Outbox payload must carry messageType and eventId");
        }
        if (traceparent != null && !envelope.hasNonNull("traceparent")) {
            envelope.put("traceparent", traceparent);
        }
        String json;
        try {
            json = mapper.writeValueAsString(envelope);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize outbox payload", e);
        }
        jdbc.update(
                "INSERT INTO outbox_messages (message_id, aggregate_id, routing_key, type, payload, "
                        + "traceparent) VALUES (?, ?, ?, ?, CAST(? AS jsonb), ?) "
                        + "ON CONFLICT (message_id) DO NOTHING",
                UUID.fromString(eventId), aggregateId, routingKey, messageType, json, traceparent);
    }

    private static String text(JsonNode node, String field) {
        JsonNode child = node.get(field);
        return child == null || child.isNull() ? null : child.asText();
    }
}

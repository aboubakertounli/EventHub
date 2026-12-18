package ma.inpt.eventhub.payment.infrastructure.persistence;

import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import ma.inpt.eventhub.payment.application.event.OutboundEvent;
import ma.inpt.eventhub.payment.application.port.out.OutboxPort;

/**
 * Outbox table access. {@link #append} joins the caller transaction; the relay methods are used by
 * {@code OutboxRelay} inside its own transaction.
 */
@Repository
public class JdbcOutboxRepository implements OutboxPort {

    public static final int SCHEMA_VERSION = 1;

    public record OutboxRecord(UUID id, String messageType, String routingKey, String payload) {}

    private final JdbcClient jdbc;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public JdbcOutboxRepository(JdbcClient jdbc, ObjectMapper objectMapper, Clock clock) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Override
    public void append(OutboundEvent event) {
        jdbc.sql("""
                INSERT INTO outbox (id, message_type, routing_key, payload, created_at)
                VALUES (:id, :type, :routingKey, CAST(:payload AS jsonb), :createdAt)
                ON CONFLICT (id) DO NOTHING
                """)
                .param("id", event.eventId())
                .param("type", event.messageType())
                .param("routingKey", event.routingKey())
                .param("payload", toJson(event))
                .param("createdAt", Timestamps.toDb(clock.instant()))
                .update();
    }

    /** Locks the oldest unpublished rows so concurrent relays (several replicas) never publish the same row. */
    public List<OutboxRecord> lockUnpublished(int limit) {
        return jdbc.sql("""
                SELECT id, message_type, routing_key, payload::text AS payload
                  FROM outbox
                 WHERE published_at IS NULL
                 ORDER BY created_at
                 LIMIT :limit
                 FOR UPDATE SKIP LOCKED
                """)
                .param("limit", limit)
                .query((rs, i) -> new OutboxRecord(rs.getObject("id", UUID.class), rs.getString("message_type"),
                        rs.getString("routing_key"), rs.getString("payload")))
                .list();
    }

    public void markPublished(UUID id) {
        jdbc.sql("UPDATE outbox SET published_at = :now, attempts = attempts + 1, last_error = NULL WHERE id = :id")
                .param("now", Timestamps.toDb(clock.instant()))
                .param("id", id)
                .update();
    }

    public void markFailed(UUID id, String error) {
        String trimmed = error == null ? null : error.substring(0, Math.min(error.length(), 500));
        jdbc.sql("UPDATE outbox SET attempts = attempts + 1, last_error = :error WHERE id = :id")
                .param("error", trimmed)
                .param("id", id)
                .update();
    }

    private String toJson(OutboundEvent event) {
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("messageType", event.messageType());
        envelope.put("schemaVersion", SCHEMA_VERSION);
        envelope.put("eventId", event.eventId().toString());
        envelope.put("occurredAt", event.occurredAt().toString());
        envelope.putAll(event.payload());
        try {
            return objectMapper.writeValueAsString(envelope);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialize " + event.messageType(), e);
        }
    }
}
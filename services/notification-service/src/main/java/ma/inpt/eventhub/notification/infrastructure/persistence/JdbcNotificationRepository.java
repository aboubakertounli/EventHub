package ma.inpt.eventhub.notification.infrastructure.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import ma.inpt.eventhub.notification.application.port.out.NotificationRepository;
import ma.inpt.eventhub.notification.domain.Notification;
import ma.inpt.eventhub.notification.domain.NotificationKind;
import ma.inpt.eventhub.notification.domain.NotificationStatus;

@Repository
public class JdbcNotificationRepository implements NotificationRepository {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final JdbcClient jdbc;
    private final ObjectMapper objectMapper;

    public JdbcNotificationRepository(JdbcClient jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean insertIfAbsent(Notification n) {
        return jdbc.sql("""
                INSERT INTO notification_log
                    (id, source_event_id, source_type, recipient, template, payload, status, attempts,
                     next_attempt_at, last_error, created_at, updated_at, sent_at)
                VALUES (:id, :sourceEventId, :sourceType, :recipient, :template, CAST(:payload AS jsonb), :status,
                        :attempts, :nextAttemptAt, :lastError, :createdAt, :updatedAt, :sentAt)
                ON CONFLICT (source_event_id, recipient) DO NOTHING
                """)
                .param("id", n.id())
                .param("sourceEventId", n.sourceEventId())
                .param("sourceType", n.sourceType())
                .param("recipient", n.recipient())
                .param("template", n.template())
                .param("payload", toJson(n.payload()))
                .param("status", n.status().name())
                .param("attempts", n.attempts())
                .param("nextAttemptAt", Timestamps.toDb(n.nextAttemptAt()))
                .param("lastError", n.lastError())
                .param("createdAt", Timestamps.toDb(n.createdAt()))
                .param("updatedAt", Timestamps.toDb(n.updatedAt()))
                .param("sentAt", Timestamps.toDb(n.sentAt()), java.sql.Types.TIMESTAMP_WITH_TIMEZONE)
                .update() == 1;
    }

    @Override
    public void save(Notification n) {
        int updated = jdbc.sql("""
                UPDATE notification_log
                   SET status = :status, attempts = :attempts, next_attempt_at = :nextAttemptAt,
                       last_error = :lastError, updated_at = :updatedAt, sent_at = :sentAt
                 WHERE id = :id
                """)
                .param("status", n.status().name())
                .param("attempts", n.attempts())
                .param("nextAttemptAt", Timestamps.toDb(n.nextAttemptAt()))
                .param("lastError", n.lastError())
                .param("updatedAt", Timestamps.toDb(n.updatedAt()))
                .param("sentAt", Timestamps.toDb(n.sentAt()), java.sql.Types.TIMESTAMP_WITH_TIMEZONE)
                .param("id", n.id())
                .update();
        if (updated != 1) {
            throw new IllegalStateException("Notification not found: " + n.id());
        }
    }

    @Override
    public void appendAttempt(UUID notificationId, int attemptNo, String outcome, String detail, Instant at) {
        jdbc.sql("""
                INSERT INTO notification_attempts (notification_id, attempt_no, outcome, detail, attempted_at)
                VALUES (:id, :no, :outcome, :detail, :at)
                """)
                .param("id", notificationId)
                .param("no", attemptNo)
                .param("outcome", outcome)
                .param("detail", detail == null ? null : detail.substring(0, Math.min(detail.length(), 500)))
                .param("at", Timestamps.toDb(at))
                .update();
    }

    @Override
    public Optional<Notification> findById(UUID id) {
        return jdbc.sql("SELECT *, payload::text AS payload_json FROM notification_log WHERE id = :id")
                .param("id", id)
                .query(this::map)
                .optional();
    }

    @Override
    public List<Notification> claimDue(Instant now, int limit, Duration lease) {
        return jdbc.sql("""
                UPDATE notification_log
                   SET next_attempt_at = :leaseUntil, updated_at = :now
                 WHERE id IN (SELECT id FROM notification_log
                               WHERE status = 'PENDING' AND next_attempt_at <= :now
                               ORDER BY next_attempt_at
                               LIMIT :limit
                               FOR UPDATE SKIP LOCKED)
             RETURNING *, payload::text AS payload_json
                """)
                .param("leaseUntil", Timestamps.toDb(now.plus(lease)))
                .param("now", Timestamps.toDb(now))
                .param("limit", limit)
                .query(this::map)
                .list();
    }

    private Notification map(ResultSet rs, int rowNum) throws SQLException {
        return Notification.restore(
                rs.getObject("id", UUID.class),
                rs.getObject("source_event_id", UUID.class),
                rs.getString("source_type"),
                kindOf(rs.getString("template")),
                rs.getString("recipient"),
                fromJson(rs.getString("payload_json")),
                NotificationStatus.valueOf(rs.getString("status")),
                rs.getInt("attempts"),
                Timestamps.read(rs, "next_attempt_at"),
                rs.getString("last_error"),
                Timestamps.read(rs, "created_at"),
                Timestamps.read(rs, "updated_at"),
                Timestamps.read(rs, "sent_at"));
    }

    private static NotificationKind kindOf(String template) {
        for (NotificationKind kind : NotificationKind.values()) {
            if (kind.template().equals(template)) {
                return kind;
            }
        }
        throw new IllegalStateException("Unknown template " + template);
    }

    private String toJson(Map<String, Object> payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialize notification payload", e);
        }
    }

    private Map<String, Object> fromJson(String json) {
        try {
            return objectMapper.readValue(json, MAP_TYPE);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot read notification payload", e);
        }
    }
}
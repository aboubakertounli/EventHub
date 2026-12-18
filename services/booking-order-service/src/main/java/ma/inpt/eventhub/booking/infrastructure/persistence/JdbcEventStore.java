package ma.inpt.eventhub.booking.infrastructure.persistence;

import java.util.List;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import ma.inpt.eventhub.booking.application.OptimisticConcurrencyException;
import ma.inpt.eventhub.booking.application.port.EventStore;
import ma.inpt.eventhub.booking.application.port.JournalEntry;
import ma.inpt.eventhub.booking.domain.event.DomainEvent;

/** PostgreSQL-backed append-only event journal. */
@Repository
public class JdbcEventStore implements EventStore {

    private static final String INSERT =
            "INSERT INTO event_journal "
                    + "(stream_id, stream_version, event_id, type, schema_version, payload, traceparent) "
                    + "VALUES (?, ?, ?, ?, ?, CAST(? AS jsonb), ?)";

    private final JdbcTemplate jdbc;
    private final EventSerializer serializer;

    public JdbcEventStore(JdbcTemplate jdbc, EventSerializer serializer) {
        this.jdbc = jdbc;
        this.serializer = serializer;
    }

    @Override
    public long append(String streamId, long expectedVersion, List<DomainEvent> events,
                       String traceparent) {
        long current = currentVersion(streamId);
        if (current != expectedVersion) {
            throw new OptimisticConcurrencyException(streamId, expectedVersion);
        }
        long version = expectedVersion;
        try {
            for (DomainEvent event : events) {
                version++;
                jdbc.update(INSERT,
                        streamId,
                        version,
                        event.eventId(),
                        serializer.typeOf(event),
                        event.schemaVersion(),
                        serializer.toJson(event),
                        traceparent);
            }
        } catch (DuplicateKeyException e) {
            throw new OptimisticConcurrencyException(streamId, expectedVersion);
        }
        return version;
    }

    @Override
    public List<DomainEvent> load(String streamId) {
        return jdbc.query(
                "SELECT type, payload::text AS payload FROM event_journal "
                        + "WHERE stream_id = ? ORDER BY stream_version",
                (rs, rowNum) -> serializer.fromJson(rs.getString("type"), rs.getString("payload")),
                streamId);
    }

    @Override
    public List<JournalEntry> loadAllFrom(long fromPositionExclusive, int limit) {
        return jdbc.query(
                "SELECT position, stream_id, stream_version, type, payload::text AS payload "
                        + "FROM event_journal WHERE position > ? ORDER BY position LIMIT ?",
                (rs, rowNum) -> new JournalEntry(
                        rs.getLong("position"),
                        rs.getString("stream_id"),
                        rs.getLong("stream_version"),
                        serializer.fromJson(rs.getString("type"), rs.getString("payload"))),
                fromPositionExclusive, limit);
    }

    private long currentVersion(String streamId) {
        Long version = jdbc.queryForObject(
                "SELECT COALESCE(MAX(stream_version), 0) FROM event_journal WHERE stream_id = ?",
                Long.class, streamId);
        return version == null ? 0L : version;
    }
}

package ma.inpt.eventhub.catalog.infrastructure.persistence;

import ma.inpt.eventhub.catalog.application.ConcurrentModificationException;
import ma.inpt.eventhub.catalog.application.port.EventRepository;
import ma.inpt.eventhub.catalog.domain.Event;
import ma.inpt.eventhub.catalog.domain.EventStatus;
import ma.inpt.eventhub.catalog.domain.TicketType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
public class JdbcEventRepository implements EventRepository {

    private static final String SELECT_EVENT = """
            SELECT id, organizer_id, title, description, venue, city, category, starts_at, status, version,
                   created_at, published_at
            FROM events
            """;

    private final JdbcClient jdbc;

    public JdbcEventRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    // ------------------------------------------------------------------ reads

    @Override
    public Optional<Event> findById(UUID id) {
        List<Row> rows = jdbc.sql(SELECT_EVENT + " WHERE id = :id")
                .param("id", id)
                .query(JdbcEventRepository::mapRow)
                .list();
        return hydrate(rows).stream().findFirst();
    }

    @Override
    public List<Event> searchPublished(SearchCriteria criteria) {
        StringBuilder sql = new StringBuilder(SELECT_EVENT).append(" WHERE status = 'PUBLISHED'");
        Map<String, Object> params = new HashMap<>();
        if (criteria.keyword() != null) {
            sql.append(" AND (title ILIKE :keyword OR description ILIKE :keyword)");
            params.put("keyword", "%" + escapeLike(criteria.keyword()) + "%");
        }
        if (criteria.date() != null) {
            LocalDate date = criteria.date();
            sql.append(" AND starts_at >= :dayStart AND starts_at < :dayEnd");
            params.put("dayStart", date.atStartOfDay().atOffset(ZoneOffset.UTC));
            params.put("dayEnd", date.plusDays(1).atStartOfDay().atOffset(ZoneOffset.UTC));
        }
        if (criteria.category() != null) {
            sql.append(" AND lower(category) = lower(:category)");
            params.put("category", criteria.category());
        }
        if (criteria.city() != null) {
            sql.append(" AND lower(city) = lower(:city)");
            params.put("city", criteria.city());
        }
        sql.append(" ORDER BY starts_at ASC, id ASC LIMIT :limit OFFSET :offset");
        params.put("limit", criteria.size());
        params.put("offset", (long) criteria.page() * criteria.size());

        List<Row> rows = jdbc.sql(sql.toString()).params(params).query(JdbcEventRepository::mapRow).list();
        return hydrate(rows);
    }

    @Override
    public List<Event> findByOrganizerId(String organizerId) {
        List<Row> rows = jdbc.sql(SELECT_EVENT + " WHERE organizer_id = :organizerId ORDER BY created_at DESC, id DESC")
                .param("organizerId", organizerId)
                .query(JdbcEventRepository::mapRow)
                .list();
        return hydrate(rows);
    }

    @Override
    public List<Event> findByStatus(EventStatus status) {
        if (status == null) {
            List<Row> rows = jdbc.sql(SELECT_EVENT + " ORDER BY created_at DESC, id DESC")
                    .query(JdbcEventRepository::mapRow)
                    .list();
            return hydrate(rows);
        }
        List<Row> rows = jdbc.sql(SELECT_EVENT + " WHERE status = :status ORDER BY created_at DESC, id DESC")
                .param("status", status.name())
                .query(JdbcEventRepository::mapRow)
                .list();
        return hydrate(rows);
    }

    // ----------------------------------------------------------------- writes

    @Override
    public Event save(Event event) {
        int updated = jdbc.sql("""
                        UPDATE events
                        SET title = :title, description = :description, venue = :venue, city = :city,
                            category = :category, starts_at = :startsAt, status = :status,
                            published_at = :publishedAt, version = version + 1, updated_at = now()
                        WHERE id = :id AND version = :version
                        """)
                .param("id", event.id())
                .param("version", event.version())
                .param("title", event.title())
                .param("description", event.description(), Types.VARCHAR)
                .param("venue", event.venue(), Types.VARCHAR)
                .param("city", event.city(), Types.VARCHAR)
                .param("category", event.category(), Types.VARCHAR)
                .param("startsAt", ts(event.startsAt()), Types.TIMESTAMP_WITH_TIMEZONE)
                .param("status", event.status().name())
                .param("publishedAt", ts(event.publishedAt()), Types.TIMESTAMP_WITH_TIMEZONE)
                .update();

        if (updated == 1) {
            // ticket types are only editable while DRAFT, so they only need rewriting then
            if (event.status() == EventStatus.DRAFT) {
                deleteTicketTypes(event.id());
                insertTicketTypes(event);
            }
            return event.withVersion(event.version() + 1);
        }

        if (event.version() == 0 && !exists(event.id())) {
            insert(event);
            insertTicketTypes(event);
            return event;
        }
        throw new ConcurrentModificationException(
                "Event " + event.id() + " was modified or removed concurrently (expected version "
                        + event.version() + ")");
    }

    @Override
    public void delete(UUID id) {
        jdbc.sql("DELETE FROM events WHERE id = :id").param("id", id).update(); // ticket_types cascade
    }

    private void insert(Event event) {
        jdbc.sql("""
                        INSERT INTO events (id, organizer_id, title, description, venue, city, category, starts_at,
                                            status, version, created_at, published_at, updated_at)
                        VALUES (:id, :organizerId, :title, :description, :venue, :city, :category, :startsAt,
                                :status, :version, :createdAt, :publishedAt, now())
                        """)
                .param("id", event.id())
                .param("organizerId", event.organizerId())
                .param("title", event.title())
                .param("description", event.description(), Types.VARCHAR)
                .param("venue", event.venue(), Types.VARCHAR)
                .param("city", event.city(), Types.VARCHAR)
                .param("category", event.category(), Types.VARCHAR)
                .param("startsAt", ts(event.startsAt()), Types.TIMESTAMP_WITH_TIMEZONE)
                .param("status", event.status().name())
                .param("version", event.version())
                .param("createdAt", ts(event.createdAt()), Types.TIMESTAMP_WITH_TIMEZONE)
                .param("publishedAt", ts(event.publishedAt()), Types.TIMESTAMP_WITH_TIMEZONE)
                .update();
    }

    private void insertTicketTypes(Event event) {
        int position = 0;
        for (TicketType ticketType : event.ticketTypes()) {
            jdbc.sql("""
                            INSERT INTO ticket_types (id, event_id, position, name, price_cents, currency, capacity)
                            VALUES (:id, :eventId, :position, :name, :priceCents, :currency, :capacity)
                            """)
                    .param("id", ticketType.id())
                    .param("eventId", event.id())
                    .param("position", position++)
                    .param("name", ticketType.name())
                    .param("priceCents", ticketType.priceCents())
                    .param("currency", ticketType.currency())
                    .param("capacity", ticketType.capacity())
                    .update();
        }
    }

    private void deleteTicketTypes(UUID eventId) {
        jdbc.sql("DELETE FROM ticket_types WHERE event_id = :id").param("id", eventId).update();
    }

    private boolean exists(UUID id) {
        return jdbc.sql("SELECT count(*) FROM events WHERE id = :id").param("id", id)
                .query(Integer.class).single() > 0;
    }

    // ---------------------------------------------------------------- mapping

    private record Row(UUID id, String organizerId, String title, String description, String venue, String city,
                       String category, Instant startsAt, EventStatus status, long version, Instant createdAt,
                       Instant publishedAt) {
    }

    private static Row mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new Row(
                rs.getObject("id", UUID.class),
                rs.getString("organizer_id"),
                rs.getString("title"),
                rs.getString("description"),
                rs.getString("venue"),
                rs.getString("city"),
                rs.getString("category"),
                instant(rs, "starts_at"),
                EventStatus.valueOf(rs.getString("status")),
                rs.getLong("version"),
                instant(rs, "created_at"),
                instant(rs, "published_at"));
    }

    private List<Event> hydrate(List<Row> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = rows.stream().map(Row::id).toList();
        Map<UUID, List<TicketType>> ticketTypes = new LinkedHashMap<>();
        jdbc.sql("""
                        SELECT id, event_id, name, price_cents, currency, capacity
                        FROM ticket_types WHERE event_id IN (:ids) ORDER BY event_id, position
                        """)
                .param("ids", ids)
                .query(rs -> {
                    UUID eventId = rs.getObject("event_id", UUID.class);
                    ticketTypes.computeIfAbsent(eventId, k -> new ArrayList<>()).add(new TicketType(
                            rs.getObject("id", UUID.class), rs.getString("name"), rs.getLong("price_cents"),
                            rs.getString("currency").strip(), rs.getInt("capacity")));
                });

        List<Event> events = new ArrayList<>(rows.size());
        for (Row row : rows) {
            events.add(Event.rehydrate(row.id(), row.organizerId(), row.title(), row.description(), row.venue(),
                    row.city(), row.category(), row.startsAt(), row.status(),
                    ticketTypes.getOrDefault(row.id(), List.of()), row.createdAt(), row.publishedAt(),
                    row.version()));
        }
        return events;
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        OffsetDateTime value = rs.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }

    /** pgjdbc cannot bind {@link Instant} directly; OffsetDateTime is supported. */
    private static OffsetDateTime ts(Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
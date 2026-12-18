package ma.inpt.eventhub.booking.infrastructure.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import ma.inpt.eventhub.booking.application.port.OrderIndexEntry;
import ma.inpt.eventhub.booking.application.port.OrderIndexPort;
import ma.inpt.eventhub.booking.domain.model.OrderStatus;
import ma.inpt.eventhub.booking.infrastructure.support.DbTime;

/** {@code order_event_index} access: cancellation-by-event lookups and {@code FOR UPDATE SKIP LOCKED} expiry leases. */
@Repository
public class JdbcOrderIndexRepository implements OrderIndexPort {

    private final JdbcClient jdbc;

    public JdbcOrderIndexRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void upsert(OrderIndexEntry entry) {
        jdbc.sql("""
                INSERT INTO order_event_index
                    (order_id, event_id, ticket_type_id, quantity, status, held_until, attendee_id, updated_at)
                VALUES (:orderId, :eventId, :ticketTypeId, :quantity, :status, :heldUntil, :attendeeId, now())
                ON CONFLICT (order_id) DO UPDATE SET
                    event_id = excluded.event_id,
                    ticket_type_id = excluded.ticket_type_id,
                    quantity = excluded.quantity,
                    status = excluded.status,
                    held_until = excluded.held_until,
                    attendee_id = excluded.attendee_id,
                    updated_at = now()
                """)
                .param("orderId", entry.orderId())
                .param("eventId", entry.catalogEventId())
                .param("ticketTypeId", entry.ticketTypeId())
                .param("quantity", entry.quantity())
                .param("status", entry.status().name())
                .param("heldUntil", DbTime.toDb(entry.heldUntil()))
                .param("attendeeId", entry.attendeeId())
                .update();
    }

    @Override
    public void updateStatus(String orderId, OrderStatus status) {
        jdbc.sql("UPDATE order_event_index SET status = :status, updated_at = now() WHERE order_id = :orderId")
                .param("status", status.name())
                .param("orderId", orderId)
                .update();
    }

    @Override
    public Optional<OrderIndexEntry> find(String orderId) {
        return jdbc.sql("SELECT * FROM order_event_index WHERE order_id = :orderId")
                .param("orderId", orderId)
                .query(this::map)
                .optional();
    }

    @Override
    public List<OrderIndexEntry> findByCatalogEventAndStatus(String catalogEventId, OrderStatus status) {
        return jdbc.sql("SELECT * FROM order_event_index WHERE event_id = :eventId AND status = :status")
                .param("eventId", catalogEventId)
                .param("status", status.name())
                .query(this::map)
                .list();
    }

    @Override
    public List<OrderIndexEntry> findByAttendeeId(String attendeeId) {
        return jdbc.sql("""
                SELECT * FROM order_event_index
                 WHERE attendee_id = :attendeeId
                 ORDER BY updated_at DESC
                """)
                .param("attendeeId", attendeeId)
                .query(this::map)
                .list();
    }

    @Override
    public List<OrderIndexEntry> leaseExpirableHolds(Instant now, int limit) {
        return jdbc.sql("""
                SELECT * FROM order_event_index
                 WHERE status = 'HELD' AND held_until IS NOT NULL AND held_until < :now
                 ORDER BY held_until
                 LIMIT :limit
                 FOR UPDATE SKIP LOCKED
                """)
                .param("now", DbTime.toDb(now))
                .param("limit", limit)
                .query(this::map)
                .list();
    }

    private OrderIndexEntry map(ResultSet rs, int rowNum) throws SQLException {
        return new OrderIndexEntry(
                rs.getString("order_id"),
                rs.getString("event_id"),
                rs.getString("ticket_type_id"),
                rs.getInt("quantity"),
                OrderStatus.valueOf(rs.getString("status")),
                DbTime.fromDb(rs.getTimestamp("held_until")),
                rs.getString("attendee_id"));
    }
}

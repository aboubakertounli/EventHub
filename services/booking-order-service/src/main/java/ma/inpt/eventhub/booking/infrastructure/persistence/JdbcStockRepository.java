package ma.inpt.eventhub.booking.infrastructure.persistence;

import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import ma.inpt.eventhub.booking.application.port.StockLine;
import ma.inpt.eventhub.booking.application.port.StockRepository;
import ma.inpt.eventhub.booking.infrastructure.support.DbTime;

/** Inventory store. {@link #lockAndGet(String)} takes a pessimistic {@code SELECT ... FOR UPDATE} row lock. */
@Repository
public class JdbcStockRepository implements StockRepository {

    private final JdbcClient jdbc;

    public JdbcStockRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<StockLine> lockAndGet(String ticketTypeId) {
        return jdbc.sql("SELECT * FROM stock_lines WHERE ticket_type_id = :id FOR UPDATE")
                .param("id", ticketTypeId)
                .query(this::map)
                .optional();
    }

    @Override
    public Optional<StockLine> get(String ticketTypeId) {
        return jdbc.sql("SELECT * FROM stock_lines WHERE ticket_type_id = :id")
                .param("id", ticketTypeId)
                .query(this::map)
                .optional();
    }

    @Override
    public boolean exists(String ticketTypeId) {
        Integer count = jdbc.sql("SELECT count(*) FROM stock_lines WHERE ticket_type_id = :id")
                .param("id", ticketTypeId)
                .query(Integer.class)
                .single();
        return count != null && count > 0;
    }

    @Override
    public void open(StockLine line) {
        jdbc.sql("""
                INSERT INTO stock_lines
                    (ticket_type_id, event_id, organizer_id, capacity, held, sold, price_cents, currency,
                     event_starts_at, version)
                VALUES (:id, :eventId, :organizerId, :capacity, :held, :sold, :priceCents, :currency,
                        :startsAt, :version)
                ON CONFLICT (ticket_type_id) DO NOTHING
                """)
                .param("id", line.ticketTypeId())
                .param("eventId", line.catalogEventId())
                .param("organizerId", line.organizerId())
                .param("capacity", line.capacity())
                .param("held", line.held())
                .param("sold", line.sold())
                .param("priceCents", line.priceCents())
                .param("currency", line.currency())
                .param("startsAt", DbTime.toDb(line.eventStartsAt()))
                .param("version", line.version())
                .update();
    }

    @Override
    public void save(StockLine line) {
        jdbc.sql("""
                UPDATE stock_lines
                   SET held = :held, sold = :sold, version = version + 1
                 WHERE ticket_type_id = :id
                """)
                .param("held", line.held())
                .param("sold", line.sold())
                .param("id", line.ticketTypeId())
                .update();
    }

    private StockLine map(java.sql.ResultSet rs, int rowNum) throws java.sql.SQLException {
        return new StockLine(
                rs.getString("ticket_type_id"),
                rs.getString("event_id"),
                rs.getString("organizer_id"),
                rs.getInt("capacity"),
                rs.getInt("held"),
                rs.getInt("sold"),
                rs.getLong("price_cents"),
                rs.getString("currency"),
                DbTime.fromDb(rs.getTimestamp("event_starts_at")),
                rs.getLong("version"));
    }
}

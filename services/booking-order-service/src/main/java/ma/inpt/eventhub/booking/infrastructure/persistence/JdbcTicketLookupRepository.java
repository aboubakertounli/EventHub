package ma.inpt.eventhub.booking.infrastructure.persistence;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import ma.inpt.eventhub.booking.application.port.TicketLookupPort;
import ma.inpt.eventhub.booking.application.port.TicketRecord;

/** {@code ticket_lookup} access: ticket code -> order / event plus check-in state. */
@Repository
public class JdbcTicketLookupRepository implements TicketLookupPort {

    private final JdbcClient jdbc;

    public JdbcTicketLookupRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void insert(TicketRecord record) {
        jdbc.sql("""
                INSERT INTO ticket_lookup (ticket_code, order_id, event_id, ticket_type_id, attendee_id, checked_in)
                VALUES (:code, :orderId, :eventId, :ticketTypeId, :attendeeId, :checkedIn)
                ON CONFLICT (ticket_code) DO NOTHING
                """)
                .param("code", record.ticketCode())
                .param("orderId", record.orderId())
                .param("eventId", record.catalogEventId())
                .param("ticketTypeId", record.ticketTypeId())
                .param("attendeeId", record.attendeeId())
                .param("checkedIn", record.checkedIn())
                .update();
    }

    @Override
    public Optional<TicketRecord> find(String ticketCode) {
        return jdbc.sql("SELECT * FROM ticket_lookup WHERE ticket_code = :code")
                .param("code", ticketCode)
                .query(this::map)
                .optional();
    }

    @Override
    public void markCheckedIn(String ticketCode) {
        jdbc.sql("UPDATE ticket_lookup SET checked_in = TRUE, checked_in_at = now() WHERE ticket_code = :code")
                .param("code", ticketCode)
                .update();
    }

    private TicketRecord map(ResultSet rs, int rowNum) throws SQLException {
        return new TicketRecord(
                rs.getString("ticket_code"),
                rs.getString("order_id"),
                rs.getString("event_id"),
                rs.getString("ticket_type_id"),
                rs.getString("attendee_id"),
                rs.getBoolean("checked_in"));
    }
}

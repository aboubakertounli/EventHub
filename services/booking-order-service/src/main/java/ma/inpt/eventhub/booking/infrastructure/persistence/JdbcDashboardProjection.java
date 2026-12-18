package ma.inpt.eventhub.booking.infrastructure.persistence;

import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import ma.inpt.eventhub.booking.application.port.DashboardProjectionPort;
import ma.inpt.eventhub.booking.application.port.DashboardRow;
import ma.inpt.eventhub.booking.domain.event.DomainEvent;
import ma.inpt.eventhub.booking.domain.event.InventoryOpened;
import ma.inpt.eventhub.booking.domain.event.PaymentRecorded;
import ma.inpt.eventhub.booking.domain.event.RefundRecorded;
import ma.inpt.eventhub.booking.domain.event.SeatsHeld;
import ma.inpt.eventhub.booking.domain.event.SeatsReleased;

/** Write side of the organizer dashboard read model; folds journal events into {@code organizer_dashboard}. */
@Repository
public class JdbcDashboardProjection implements DashboardProjectionPort {

    private final JdbcClient jdbc;

    public JdbcDashboardProjection(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void project(DomainEvent event) {
        switch (event) {
            case InventoryOpened e -> jdbc.sql("""
                    INSERT INTO organizer_dashboard (ticket_type_id, event_id, capacity, held, sold, revenue_cents)
                    VALUES (:id, :eventId, :capacity, 0, 0, 0)
                    ON CONFLICT (ticket_type_id) DO UPDATE SET
                        event_id = excluded.event_id, capacity = excluded.capacity
                    """)
                    .param("id", e.ticketTypeId())
                    .param("eventId", e.catalogEventId())
                    .param("capacity", e.capacity())
                    .update();
            case SeatsHeld e -> jdbc.sql(
                    "UPDATE organizer_dashboard SET held = held + :q WHERE ticket_type_id = :id")
                    .param("q", e.quantity()).param("id", e.ticketTypeId()).update();
            case SeatsReleased e -> jdbc.sql(
                    "UPDATE organizer_dashboard SET held = GREATEST(0, held - :q) WHERE ticket_type_id = :id")
                    .param("q", e.quantity()).param("id", e.ticketTypeId()).update();
            case PaymentRecorded e -> jdbc.sql("""
                    UPDATE organizer_dashboard
                       SET held = GREATEST(0, held - :q), sold = sold + :q, revenue_cents = revenue_cents + :amount
                     WHERE ticket_type_id = :id
                    """)
                    .param("q", e.quantity()).param("amount", e.amountCents())
                    .param("id", e.ticketTypeId()).update();
            case RefundRecorded e -> jdbc.sql("""
                    UPDATE organizer_dashboard
                       SET sold = GREATEST(0, sold - :q),
                           revenue_cents = GREATEST(0, revenue_cents - :amount)
                     WHERE ticket_type_id = :id
                    """)
                    .param("q", e.quantity()).param("amount", e.amountCents())
                    .param("id", e.ticketTypeId()).update();
            default -> {
                // PaymentRequested / OrderExpired / RefundRequested / TicketsIssued / TicketCheckedIn /
                // LatePaymentReceived / PaymentDeclined carry no dashboard-visible stock change.
            }
        }
    }

    @Override
    public void reset() {
        jdbc.sql("DELETE FROM organizer_dashboard").update();
    }

    @Override
    public List<DashboardRow> findByCatalogEvent(String catalogEventId) {
        return jdbc.sql("""
                SELECT ticket_type_id, event_id, capacity, held, sold, revenue_cents
                  FROM organizer_dashboard
                 WHERE event_id = :eventId
                 ORDER BY ticket_type_id
                """)
                .param("eventId", catalogEventId)
                .query((rs, n) -> new DashboardRow(
                        rs.getString("ticket_type_id"),
                        rs.getString("event_id"),
                        rs.getInt("capacity"),
                        rs.getInt("held"),
                        rs.getInt("sold"),
                        rs.getLong("revenue_cents")))
                .list();
    }
}

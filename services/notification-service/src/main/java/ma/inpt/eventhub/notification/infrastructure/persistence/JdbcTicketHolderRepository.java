package ma.inpt.eventhub.notification.infrastructure.persistence;

import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import ma.inpt.eventhub.notification.application.port.out.TicketHolderRepository;

@Repository
public class JdbcTicketHolderRepository implements TicketHolderRepository {

    private final JdbcClient jdbc;

    public JdbcTicketHolderRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void register(String catalogEventId, Holder holder) {
        jdbc.sql("""
                INSERT INTO ticket_holders (catalog_event_id, order_id, customer_id, recipient)
                VALUES (:eventId, :orderId, :customerId, :recipient)
                ON CONFLICT DO NOTHING
                """)
                .param("eventId", catalogEventId)
                .param("orderId", holder.orderId())
                .param("customerId", holder.customerId())
                .param("recipient", holder.recipient())
                .update();
    }

    @Override
    public List<Holder> findByCatalogEvent(String catalogEventId) {
        return jdbc.sql("""
                SELECT order_id, customer_id, recipient FROM ticket_holders
                 WHERE catalog_event_id = :eventId
                 ORDER BY created_at, order_id
                """)
                .param("eventId", catalogEventId)
                .query((rs, i) -> new Holder(rs.getString("order_id"), rs.getString("customer_id"),
                        rs.getString("recipient")))
                .list();
    }
}
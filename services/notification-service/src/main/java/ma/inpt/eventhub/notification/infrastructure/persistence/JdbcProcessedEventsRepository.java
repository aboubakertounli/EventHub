package ma.inpt.eventhub.notification.infrastructure.persistence;

import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import ma.inpt.eventhub.notification.application.port.out.ProcessedEventsPort;

@Repository
public class JdbcProcessedEventsRepository implements ProcessedEventsPort {

    private final JdbcClient jdbc;

    public JdbcProcessedEventsRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean markProcessed(UUID eventId, String messageType) {
        return jdbc.sql("""
                INSERT INTO processed_events (event_id, message_type) VALUES (:id, :type)
                ON CONFLICT (event_id) DO NOTHING
                """)
                .param("id", eventId)
                .param("type", messageType)
                .update() == 1;
    }
}
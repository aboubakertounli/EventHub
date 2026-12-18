package ma.inpt.eventhub.booking.infrastructure.persistence;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import ma.inpt.eventhub.booking.application.port.ProcessedEventPort;

/** Idempotency guard backed by {@code processed_events}. */
@Repository
public class JdbcProcessedEvents implements ProcessedEventPort {

    private final JdbcTemplate jdbc;

    public JdbcProcessedEvents(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean tryMarkProcessed(String consumer, UUID eventId) {
        int inserted = jdbc.update(
                "INSERT INTO processed_events (event_id, consumer) VALUES (?, ?) "
                        + "ON CONFLICT (event_id, consumer) DO NOTHING",
                eventId, consumer);
        return inserted == 1;
    }
}

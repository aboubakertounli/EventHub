package ma.inpt.eventhub.booking.infrastructure.persistence;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import ma.inpt.eventhub.booking.application.port.CheckpointPort;

/** {@code projection_checkpoint} access. */
@Repository
public class JdbcCheckpoint implements CheckpointPort {

    private final JdbcTemplate jdbc;

    public JdbcCheckpoint(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public long get(String name) {
        Long position = jdbc.queryForObject(
                "SELECT position FROM projection_checkpoint WHERE name = ?", Long.class, name);
        return position == null ? 0L : position;
    }

    @Override
    public void set(String name, long position) {
        jdbc.update(
                "INSERT INTO projection_checkpoint (name, position) VALUES (?, ?) "
                        + "ON CONFLICT (name) DO UPDATE SET position = EXCLUDED.position",
                name, position);
    }
}

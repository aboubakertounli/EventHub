package ma.inpt.eventhub.booking.infrastructure.support;

import java.sql.Timestamp;
import java.time.Instant;

/** Null-safe conversions between {@link Instant} and JDBC {@link Timestamp} for TIMESTAMPTZ columns. */
public final class DbTime {

    private DbTime() {
    }

    public static Timestamp toDb(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    public static Instant fromDb(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}

package ma.inpt.eventhub.booking.infrastructure.persistence;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/** Helpers for mapping {@link Instant} to/from PostgreSQL {@code timestamptz}. */
final class SqlTime {

    private SqlTime() {
    }

    static OffsetDateTime toDb(Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }

    static Instant fromDb(OffsetDateTime odt) {
        return odt == null ? null : odt.toInstant();
    }
}

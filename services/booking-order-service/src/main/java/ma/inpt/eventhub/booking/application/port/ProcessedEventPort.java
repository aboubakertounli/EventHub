package ma.inpt.eventhub.booking.application.port;

import java.util.UUID;

/** Idempotency guard for inbound integration messages ({@code processed_events} table). */
public interface ProcessedEventPort {

    /**
     * Atomically record that {@code eventId} has been handled by {@code consumer}.
     *
     * @return {@code true} if this is the first time (proceed); {@code false} if already processed
     */
    boolean tryMarkProcessed(String consumer, UUID eventId);
}

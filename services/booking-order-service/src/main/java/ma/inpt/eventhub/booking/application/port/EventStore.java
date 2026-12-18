package ma.inpt.eventhub.booking.application.port;

import java.util.List;

import ma.inpt.eventhub.booking.domain.event.DomainEvent;

/**
 * Append-only event journal. Appends are optimistic: {@code expectedVersion} must match the
 * current stream version or a concurrency conflict is raised.
 */
public interface EventStore {

    /**
     * Append events to a stream.
     *
     * @return the new stream version after appending
     */
    long append(String streamId, long expectedVersion, List<DomainEvent> events, String traceparent);

    /** Load the full ordered event stream for an aggregate. */
    List<DomainEvent> load(String streamId);

    /** Load journal entries with {@code position > fromPositionExclusive}, ordered by position. */
    List<JournalEntry> loadAllFrom(long fromPositionExclusive, int limit);
}

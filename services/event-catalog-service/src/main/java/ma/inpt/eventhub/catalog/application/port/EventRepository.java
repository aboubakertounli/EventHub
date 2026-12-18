package ma.inpt.eventhub.catalog.application.port;

import ma.inpt.eventhub.catalog.domain.Event;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Persistence port of the Event aggregate. */
public interface EventRepository {

    Optional<Event> findById(UUID id);

    /**
     * Inserts a new aggregate or updates an existing one using optimistic locking on {@link Event#version()}.
     *
     * @return the aggregate carrying its new persisted version
     * @throws ma.inpt.eventhub.catalog.application.ConcurrentModificationException if the row changed meanwhile
     */
    Event save(Event event);

    void delete(UUID id);

    /** Only PUBLISHED events matching the criteria, ordered by start date. */
    List<Event> searchPublished(SearchCriteria criteria);

    /** All events owned by {@code organizerId}, newest first. */
    List<Event> findByOrganizerId(String organizerId);

    /** Events in {@code status}, newest first. {@code status} null means every status. */
    List<Event> findByStatus(ma.inpt.eventhub.catalog.domain.EventStatus status);

    /**
     * @param keyword free text matched against title and description (nullable)
     * @param date    day (UTC) on which the event starts (nullable)
     * @param category exact category, case-insensitive (nullable)
     * @param city    exact city, case-insensitive (nullable)
     */
    record SearchCriteria(String keyword, java.time.LocalDate date, String category, String city, int page,
                          int size) {
    }
}
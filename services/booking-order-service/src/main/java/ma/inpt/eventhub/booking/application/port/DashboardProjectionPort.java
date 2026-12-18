package ma.inpt.eventhub.booking.application.port;

import java.util.List;

import ma.inpt.eventhub.booking.domain.event.DomainEvent;

/** Write side of the organizer dashboard read model. */
public interface DashboardProjectionPort {

    /** Fold a single journal event into the dashboard. Must be idempotent per position. */
    void project(DomainEvent event);

    /** Remove all dashboard rows (used before a full replay). */
    void reset();

    List<DashboardRow> findByCatalogEvent(String catalogEventId);
}

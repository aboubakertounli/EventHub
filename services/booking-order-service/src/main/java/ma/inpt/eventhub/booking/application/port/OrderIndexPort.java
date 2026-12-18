package ma.inpt.eventhub.booking.application.port;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import ma.inpt.eventhub.booking.domain.model.OrderStatus;

/** Read/write access to the {@code order_event_index} projection. */
public interface OrderIndexPort {

    void upsert(OrderIndexEntry entry);

    void updateStatus(String orderId, OrderStatus status);

    Optional<OrderIndexEntry> find(String orderId);

    List<OrderIndexEntry> findByCatalogEventAndStatus(String catalogEventId, OrderStatus status);

    List<OrderIndexEntry> findByAttendeeId(String attendeeId);

    /**
     * Lease a batch of expirable HELD orders using {@code FOR UPDATE SKIP LOCKED} so concurrent
     * workers never process the same order.
     */
    List<OrderIndexEntry> leaseExpirableHolds(Instant now, int limit);
}

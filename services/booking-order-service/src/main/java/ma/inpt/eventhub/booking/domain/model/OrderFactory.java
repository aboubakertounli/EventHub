package ma.inpt.eventhub.booking.domain.model;

import java.util.List;

import ma.inpt.eventhub.booking.domain.event.DomainEvent;

/**
 * Rebuilds an {@link Order} aggregate by folding its event stream. This is the only sanctioned
 * way to obtain an {@code Order} instance.
 */
public final class OrderFactory {

    private OrderFactory() {
    }

    public static Order rebuild(List<DomainEvent> events) {
        if (events == null || events.isEmpty()) {
            throw new IllegalArgumentException("cannot rebuild an order from an empty event stream");
        }
        Order order = new Order();
        for (DomainEvent event : events) {
            order.apply(event);
        }
        return order;
    }

    /** Alias of {@link #rebuild(List)}. */
    public static Order from(List<DomainEvent> events) {
        return rebuild(events);
    }

    /** Create an empty aggregate used to issue the very first ({@code SeatsHeld}) command. */
    public static Order empty() {
        return new Order();
    }
}

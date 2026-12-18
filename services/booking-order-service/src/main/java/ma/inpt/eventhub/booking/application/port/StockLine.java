package ma.inpt.eventhub.booking.application.port;

import java.time.Instant;

import ma.inpt.eventhub.booking.domain.model.Inventory;
import ma.inpt.eventhub.booking.domain.model.Money;

/** Persistent inventory + pricing position for a ticket type. */
public record StockLine(
        String ticketTypeId,
        String catalogEventId,
        String organizerId,
        int capacity,
        int held,
        int sold,
        long priceCents,
        String currency,
        Instant eventStartsAt,
        long version) {

    public Inventory inventory() {
        return new Inventory(capacity, held, sold);
    }

    public Money unitPrice() {
        return new Money(priceCents, currency);
    }

    public StockLine withInventory(Inventory inventory) {
        return new StockLine(ticketTypeId, catalogEventId, organizerId, inventory.capacity(),
                inventory.held(), inventory.sold(), priceCents, currency, eventStartsAt, version);
    }
}

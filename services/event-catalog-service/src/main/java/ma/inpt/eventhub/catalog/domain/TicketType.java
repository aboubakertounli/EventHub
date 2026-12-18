package ma.inpt.eventhub.catalog.domain;

import java.util.UUID;

/** Value object: a category of tickets sold for an event. */
public record TicketType(UUID id, String name, long priceCents, String currency, int capacity) {

    public static final String DEFAULT_CURRENCY = "MAD";
    public static final int MAX_NAME_LENGTH = 100;

    public TicketType {
        if (id == null) {
            throw new InvalidEventException("Ticket type id is required");
        }
        if (name == null || name.isBlank()) {
            throw new InvalidEventException("Ticket type name is required");
        }
        name = name.strip();
        if (name.length() > MAX_NAME_LENGTH) {
            throw new InvalidEventException("Ticket type name must be at most " + MAX_NAME_LENGTH + " characters");
        }
        if (priceCents < 0) {
            throw new InvalidEventException("Ticket type price must not be negative");
        }
        if (!DEFAULT_CURRENCY.equals(currency)) {
            throw new InvalidEventException("Only " + DEFAULT_CURRENCY + " is supported");
        }
        if (capacity <= 0) {
            throw new InvalidEventException("Ticket type capacity must be positive");
        }
    }

    /** New ticket type in the default currency with a generated id. */
    public static TicketType create(String name, long priceCents, int capacity) {
        return new TicketType(UUID.randomUUID(), name, priceCents, DEFAULT_CURRENCY, capacity);
    }
}

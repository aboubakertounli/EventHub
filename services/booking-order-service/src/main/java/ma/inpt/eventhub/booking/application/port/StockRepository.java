package ma.inpt.eventhub.booking.application.port;

import java.util.Optional;

/** Inventory store. {@link #lockAndGet(String)} must take a row lock (SELECT ... FOR UPDATE). */
public interface StockRepository {

    Optional<StockLine> lockAndGet(String ticketTypeId);

    Optional<StockLine> get(String ticketTypeId);

    boolean exists(String ticketTypeId);

    /** Insert a fresh inventory line (idempotent: no-op if it already exists). */
    void open(StockLine line);

    /** Persist held/sold changes for an existing line. */
    void save(StockLine line);
}

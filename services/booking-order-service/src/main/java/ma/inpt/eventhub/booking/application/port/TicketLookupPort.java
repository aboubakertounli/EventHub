package ma.inpt.eventhub.booking.application.port;

import java.util.Optional;

/** Read/write access to the {@code ticket_lookup} table. */
public interface TicketLookupPort {

    void insert(TicketRecord record);

    Optional<TicketRecord> find(String ticketCode);

    void markCheckedIn(String ticketCode);
}

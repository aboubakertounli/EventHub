package ma.inpt.eventhub.qr.qr;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import ma.inpt.eventhub.qr.storage.TicketImageStore;

/**
 * The function body: for every ticket render the QR PNG and upload it. Stateless and idempotent: the object key is
 * derived from the ticket code and the image is deterministic, so processing a message twice just rewrites the
 * same object.
 */
@Component
public class GenerateTicketQrCodes {

    private static final Logger log = LoggerFactory.getLogger(GenerateTicketQrCodes.class);

    private final QrCodeGenerator generator;
    private final TicketImageStore store;

    public GenerateTicketQrCodes(QrCodeGenerator generator, TicketImageStore store) {
        this.generator = generator;
        this.store = store;
    }

    /** @return the number of images stored */
    public int apply(List<TicketRef> tickets) {
        for (TicketRef ticket : tickets) {
            store.put(ticket.objectKey(), generator.png(ticket.code()));
            log.info("Stored QR code for ticket {} at {}", ticket.code(), ticket.objectKey());
        }
        return tickets.size();
    }
}
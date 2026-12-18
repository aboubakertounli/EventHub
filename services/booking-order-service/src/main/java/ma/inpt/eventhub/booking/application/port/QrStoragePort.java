package ma.inpt.eventhub.booking.application.port;

import java.util.Optional;

/** Fetches the rendered QR image for a ticket code from object storage. */
public interface QrStoragePort {

    Optional<byte[]> fetchQr(String ticketCode);
}

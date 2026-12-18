package ma.inpt.eventhub.qr.storage;

/** Object storage for ticket images. */
public interface TicketImageStore {

    /** Stores (or overwrites) a PNG under the given key. */
    void put(String objectKey, byte[] png);
}
package ma.inpt.eventhub.booking.application.port;

/** Stores the last journal position consumed by a named projection. */
public interface CheckpointPort {

    long get(String name);

    void set(String name, long position);
}

package ma.inpt.eventhub.booking.application;

/** Raised when an append's expected version does not match the stored stream version. */
public class OptimisticConcurrencyException extends RuntimeException {

    public OptimisticConcurrencyException(String streamId, long expectedVersion) {
        super("Concurrency conflict on stream '" + streamId + "' at expected version "
                + expectedVersion);
    }
}

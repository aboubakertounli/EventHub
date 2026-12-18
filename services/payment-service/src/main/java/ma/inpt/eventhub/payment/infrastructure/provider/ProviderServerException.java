package ma.inpt.eventhub.payment.infrastructure.provider;

/** Provider answered 5xx (or an unusable body): transient, retryable, counts as a circuit breaker failure. */
public class ProviderServerException extends RuntimeException {

    public ProviderServerException(String message) {
        super(message);
    }
}
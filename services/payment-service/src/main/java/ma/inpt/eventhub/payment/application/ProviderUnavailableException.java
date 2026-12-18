package ma.inpt.eventhub.payment.application;

/**
 * The provider is (temporarily) unreachable for an operation whose outcome cannot be reported as a message
 * (refunds). The attempt stays PENDING and the inbound message is retried / dead-lettered.
 */
public class ProviderUnavailableException extends RuntimeException {

    public ProviderUnavailableException(String message) {
        super(message);
    }
}
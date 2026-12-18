package ma.inpt.eventhub.payment.infrastructure.provider;

/** Provider answered 4xx: our request is refused, retrying is pointless and the provider is healthy. */
public class ProviderClientException extends RuntimeException {

    private final int status;

    public ProviderClientException(int status) {
        super("Provider rejected request with HTTP " + status);
        this.status = status;
    }

    public int status() {
        return status;
    }
}
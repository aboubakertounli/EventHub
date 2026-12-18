package ma.inpt.eventhub.payment.application;

/** The request is semantically invalid and retrying it would never help (poison message). */
public class UnprocessableRequestException extends RuntimeException {

    public UnprocessableRequestException(String message) {
        super(message);
    }
}
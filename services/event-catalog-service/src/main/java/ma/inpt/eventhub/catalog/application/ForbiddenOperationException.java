package ma.inpt.eventhub.catalog.application;

public class ForbiddenOperationException extends ApplicationException {

    public ForbiddenOperationException(String message) {
        super(message);
    }
}
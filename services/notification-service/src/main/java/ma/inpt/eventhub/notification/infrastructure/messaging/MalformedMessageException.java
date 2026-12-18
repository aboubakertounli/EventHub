package ma.inpt.eventhub.notification.infrastructure.messaging;

import org.springframework.amqp.AmqpRejectAndDontRequeueException;

/** Poison message: never retried, sent to the dead-letter queue. */
public class MalformedMessageException extends AmqpRejectAndDontRequeueException {

    public MalformedMessageException(String message) {
        super(message);
    }

    public MalformedMessageException(String message, Throwable cause) {
        super(message, cause);
    }
}
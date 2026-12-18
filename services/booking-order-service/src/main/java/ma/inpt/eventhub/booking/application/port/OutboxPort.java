package ma.inpt.eventhub.booking.application.port;

/**
 * Transactional outbox. Messages are inserted in the same transaction as the event append and
 * relayed to the broker asynchronously.
 */
public interface OutboxPort {

    void enqueue(String aggregateId, String routingKey, Object payload, String traceparent);
}

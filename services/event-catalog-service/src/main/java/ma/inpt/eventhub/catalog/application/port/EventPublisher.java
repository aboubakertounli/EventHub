package ma.inpt.eventhub.catalog.application.port;

import ma.inpt.eventhub.catalog.domain.DomainEvent;

/**
 * Outbound port announcing domain decisions to other services. The implementation must be transactional with
 * the caller (transactional outbox) so that a decision and its announcement are persisted atomically.
 */
public interface EventPublisher {

    void publish(DomainEvent event);
}
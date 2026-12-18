package ma.inpt.eventhub.catalog.infrastructure.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import ma.inpt.eventhub.catalog.application.port.EventPublisher;
import ma.inpt.eventhub.catalog.domain.DomainEvent;
import ma.inpt.eventhub.catalog.infrastructure.messaging.OutboxMessageMapper.OutboxMessage;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link EventPublisher} implemented as a transactional outbox: the message row joins the caller's transaction,
 * so the aggregate change and its announcement commit or roll back together. {@link OutboxRelay} ships it.
 */
@Component
public class OutboxWriter implements EventPublisher {

    private final JdbcClient jdbc;
    private final OutboxMessageMapper mapper;

    public OutboxWriter(JdbcClient jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.mapper = new OutboxMessageMapper(objectMapper);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void publish(DomainEvent event) {
        OutboxMessage message = mapper.map(event);
        jdbc.sql("""
                        INSERT INTO outbox_messages (id, aggregate_id, message_type, routing_key, payload)
                        VALUES (:id, :aggregateId, :messageType, :routingKey, CAST(:payload AS jsonb))
                        """)
                .param("id", message.id())
                .param("aggregateId", message.aggregateId())
                .param("messageType", message.messageType())
                .param("routingKey", message.routingKey())
                .param("payload", message.payload())
                .update();
    }
}
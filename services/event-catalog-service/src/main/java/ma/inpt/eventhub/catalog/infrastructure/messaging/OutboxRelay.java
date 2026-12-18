package ma.inpt.eventhub.catalog.infrastructure.messaging;

import ma.inpt.eventhub.catalog.infrastructure.config.OutboxProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

/**
 * Polls the outbox and publishes pending rows to the RabbitMQ topic exchange with publisher confirms.
 * Delivery is at-least-once (a crash between the confirm and the commit republishes); consumers de-duplicate on
 * the message {@code eventId}. Rows are claimed with {@code FOR UPDATE SKIP LOCKED}, so several instances can run.
 * Publishing stops at the first failure to preserve ordering.
 */
@Component
@ConditionalOnProperty(prefix = "eventhub.outbox", name = "enabled", havingValue = "true", matchIfMissing = true)
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private record Pending(UUID id, String messageType, String routingKey, String payload) {
    }

    private final JdbcClient jdbc;
    private final RabbitTemplate rabbitTemplate;
    private final TransactionTemplate transactions;
    private final OutboxProperties properties;

    public OutboxRelay(JdbcClient jdbc, RabbitTemplate rabbitTemplate, PlatformTransactionManager txManager,
                       OutboxProperties properties) {
        this.jdbc = jdbc;
        this.rabbitTemplate = rabbitTemplate;
        this.transactions = new TransactionTemplate(txManager);
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${eventhub.outbox.poll-interval-ms:500}")
    public void relay() {
        try {
            int sent = publishPending();
            if (sent > 0) {
                log.debug("Relayed {} outbox message(s)", sent);
            }
        } catch (RuntimeException e) {
            log.warn("Outbox relay cycle failed: {}", e.toString());
        }
    }

    /** Publishes one batch; returns how many messages were confirmed by the broker. */
    int publishPending() {
        Integer sent = transactions.execute(status -> {
            List<Pending> batch = jdbc.sql("""
                            SELECT id, message_type, routing_key, payload::text AS payload
                            FROM outbox_messages
                            WHERE published_at IS NULL
                            ORDER BY created_at, id
                            LIMIT :limit
                            FOR UPDATE SKIP LOCKED
                            """)
                    .param("limit", properties.batchSize())
                    .query((rs, n) -> new Pending(rs.getObject("id", UUID.class), rs.getString("message_type"),
                            rs.getString("routing_key"), rs.getString("payload")))
                    .list();

            int count = 0;
            for (Pending message : batch) {
                try {
                    send(message);
                } catch (RuntimeException e) {
                    log.warn("Failed to publish outbox message {} ({}): {}", message.id(), message.messageType(),
                            e.toString());
                    jdbc.sql("UPDATE outbox_messages SET attempts = attempts + 1, last_error = :error WHERE id = :id")
                            .param("error", truncate(e.toString()))
                            .param("id", message.id())
                            .update();
                    break;
                }
                jdbc.sql("UPDATE outbox_messages SET published_at = now(), last_error = NULL WHERE id = :id")
                        .param("id", message.id())
                        .update();
                count++;
            }
            return count;
        });
        return sent == null ? 0 : sent;
    }

    private void send(Pending pending) {
        MessageProperties props = new MessageProperties();
        props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        props.setContentEncoding(StandardCharsets.UTF_8.name());
        props.setMessageId(pending.id().toString());
        props.setType(pending.messageType());
        props.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        Message message = MessageBuilder.withBody(pending.payload().getBytes(StandardCharsets.UTF_8))
                .andProperties(props).build();

        rabbitTemplate.invoke(operations -> {
            operations.send(properties.exchange(), pending.routingKey(), message);
            operations.waitForConfirmsOrDie(properties.confirmTimeout().toMillis());
            return null;
        });
    }

    private static String truncate(String value) {
        return value.length() <= 1000 ? value : value.substring(0, 1000);
    }
}
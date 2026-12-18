package ma.inpt.eventhub.payment.infrastructure.messaging;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import ma.inpt.eventhub.payment.infrastructure.persistence.JdbcOutboxRepository;
import ma.inpt.eventhub.payment.infrastructure.persistence.JdbcOutboxRepository.OutboxRecord;

/**
 * Relays outbox rows to RabbitMQ. Delivery is at-least-once: a row is only marked published after the broker
 * confirmed it, so a crash in between re-sends it (consumers are idempotent on {@code eventId}).
 */
@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final JdbcOutboxRepository outbox;
    private final RabbitTemplate rabbitTemplate;
    private final TransactionTemplate transactionTemplate;
    private final MessagingProperties messaging;
    private final OutboxProperties properties;

    public OutboxRelay(JdbcOutboxRepository outbox, RabbitTemplate rabbitTemplate,
                       PlatformTransactionManager transactionManager, MessagingProperties messaging,
                       OutboxProperties properties) {
        this.outbox = outbox;
        this.rabbitTemplate = rabbitTemplate;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.messaging = messaging;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${eventhub.outbox.poll-interval-ms:500}")
    public void relay() {
        try {
            int published;
            do {
                published = transactionTemplate.execute(status -> relayBatch());
            } while (published >= properties.batchSize());
        } catch (RuntimeException e) {
            log.warn("Outbox relay run failed: {}", e.toString());
        }
    }

    /** @return number of rows published in this batch */
    int relayBatch() {
        List<OutboxRecord> batch = outbox.lockUnpublished(properties.batchSize());
        int published = 0;
        for (OutboxRecord record : batch) {
            try {
                publish(record);
                outbox.markPublished(record.id());
                published++;
            } catch (RuntimeException e) {
                // Keep ordering: stop at the first failure, retry on the next tick.
                log.warn("Cannot publish outbox message {} ({}): {}", record.id(), record.routingKey(),
                        e.toString());
                outbox.markFailed(record.id(), e.toString());
                break;
            }
        }
        return published;
    }

    private void publish(OutboxRecord record) {
        Message message = MessageBuilder
                .withBody(record.payload().getBytes(StandardCharsets.UTF_8))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .setContentEncoding("UTF-8")
                .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                .setMessageId(record.id().toString())
                .setType(record.messageType())
                .setHeader("type", record.messageType())
                .build();
        UUID id = record.id();
        rabbitTemplate.invoke(operations -> {
            operations.send(messaging.exchange(), record.routingKey(), message);
            operations.waitForConfirmsOrDie(properties.confirmTimeoutMs());
            return null;
        });
        log.debug("Published {} {}", record.routingKey(), id);
    }
}
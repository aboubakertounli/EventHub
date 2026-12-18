package ma.inpt.eventhub.booking.infrastructure.messaging;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Relays the transactional outbox to RabbitMQ. A batch is leased with
 * {@code FOR UPDATE SKIP LOCKED}; consumers are idempotent on message id.
 */
@Component
public class OutboxRelay {

    private static final int BATCH = 100;

    private record OutboxRow(long id, String messageId, String routingKey, String type,
                             String payload, String traceparent) {
    }

    private static final RowMapper<OutboxRow> MAPPER = (rs, rowNum) -> new OutboxRow(
            rs.getLong("id"),
            rs.getString("message_id"),
            rs.getString("routing_key"),
            rs.getString("type"),
            rs.getString("payload"),
            rs.getString("traceparent"));

    private final JdbcTemplate jdbc;
    private final RabbitTemplate rabbitTemplate;

    public OutboxRelay(JdbcTemplate jdbc, RabbitTemplate rabbitTemplate) {
        this.jdbc = jdbc;
        this.rabbitTemplate = rabbitTemplate;
    }

    @Scheduled(fixedDelayString = "${booking.outbox.relay-delay-ms:1000}")
    @Transactional
    public void relay() {
        List<OutboxRow> rows = jdbc.query(
                "SELECT id, message_id, routing_key, type, payload::text AS payload, "
                        + "traceparent FROM outbox_messages WHERE sent_at IS NULL ORDER BY id "
                        + "FOR UPDATE SKIP LOCKED LIMIT ?",
                MAPPER, BATCH);
        for (OutboxRow row : rows) {
            MessageProperties props = new MessageProperties();
            props.setContentType(MessageProperties.CONTENT_TYPE_JSON);
            props.setContentEncoding(StandardCharsets.UTF_8.name());
            props.setMessageId(row.messageId());
            props.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
            props.setType(row.type());
            props.setHeader("type", row.type());
            if (row.traceparent() != null) {
                props.setHeader("traceparent", row.traceparent());
            }
            Message message = MessageBuilder
                    .withBody(row.payload().getBytes(StandardCharsets.UTF_8))
                    .andProperties(props)
                    .build();
            rabbitTemplate.send(RabbitConfig.EXCHANGE, row.routingKey(), message);
            jdbc.update(
                    "UPDATE outbox_messages SET sent_at = now(), attempts = attempts + 1 WHERE id = ?",
                    row.id());
        }
    }
}

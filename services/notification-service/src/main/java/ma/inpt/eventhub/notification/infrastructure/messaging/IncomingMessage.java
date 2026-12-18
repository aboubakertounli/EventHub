package ma.inpt.eventhub.notification.infrastructure.messaging;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import ma.inpt.eventhub.contracts.MessageTypes;

/**
 * Envelope of an inbound message. The contract puts {@code messageType} and {@code eventId} in the JSON body; to
 * interoperate with producers that only set them as AMQP metadata, the type falls back to the {@code type}
 * header / property then to the routing key, and the id to the AMQP message id, then to a hash of the body
 * (stable across redeliveries, so idempotency is preserved).
 */
record IncomingMessage(JsonNode body, String type, UUID eventId) {

    private static final Map<String, String> TYPE_BY_ROUTING_KEY = Map.of(
            "tickets.issued", MessageTypes.TICKETS_ISSUED,
            "ticket.issued", MessageTypes.TICKETS_ISSUED,
            "reminder.due", MessageTypes.REMINDER_DUE,
            "event.cancelled", MessageTypes.EVENT_CANCELLED);

    static IncomingMessage parse(Message message, ObjectMapper mapper) {
        JsonNode body;
        try {
            body = mapper.readTree(message.getBody());
        } catch (IOException e) {
            throw new MalformedMessageException("Message body is not valid JSON", e);
        }
        if (body == null || !body.isObject()) {
            throw new MalformedMessageException("Message body is not a JSON object");
        }
        MessageProperties props = message.getMessageProperties();
        String type = text(body, "messageType");
        if (type == null && props != null) {
            Object header = props.getHeader("type");
            type = header != null ? header.toString() : props.getType();
        }
        if (type == null && props != null && props.getReceivedRoutingKey() != null) {
            type = TYPE_BY_ROUTING_KEY.get(props.getReceivedRoutingKey());
        }
        if (type == null) {
            throw new MalformedMessageException("Cannot determine the message type");
        }
        return new IncomingMessage(body, type, eventIdOf(body, props, message.getBody()));
    }

    private static UUID eventIdOf(JsonNode body, MessageProperties props, byte[] raw) {
        String id = text(body, "eventId");
        if (id == null && props != null) {
            id = props.getMessageId();
        }
        if (id != null) {
            try {
                return UUID.fromString(id);
            } catch (IllegalArgumentException e) {
                return UUID.nameUUIDFromBytes(id.getBytes(StandardCharsets.UTF_8));
            }
        }
        return UUID.nameUUIDFromBytes(raw);
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() || value.asText().isBlank() ? null : value.asText();
    }
}
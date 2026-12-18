package ma.inpt.eventhub.payment.application.event;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Integration event to publish on {@code eventhub.integration}.
 *
 * @param payload business fields, flattened next to the envelope fields on the wire
 */
public record OutboundEvent(String messageType, UUID eventId, Instant occurredAt, Map<String, Object> payload) {

    public String routingKey() {
        return RoutingKeys.of(messageType);
    }
}
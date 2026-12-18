package ma.inpt.eventhub.catalog.infrastructure;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import ma.inpt.eventhub.catalog.domain.DomainEvent;
import ma.inpt.eventhub.catalog.domain.TicketType;
import ma.inpt.eventhub.catalog.infrastructure.messaging.OutboxMessageMapper;
import ma.inpt.eventhub.catalog.infrastructure.messaging.OutboxMessageMapper.OutboxMessage;
import ma.inpt.eventhub.contracts.MessageTypes;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The produced payloads must carry every field the contract schemas require. */
class OutboxMessageMapperTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private final OutboxMessageMapper mapper = new OutboxMessageMapper(JSON);
    private final Instant now = Instant.parse("2026-01-01T10:00:00Z");

    @Test
    void eventPublishedMatchesSchema() throws IOException {
        UUID eventId = UUID.randomUUID();
        TicketType standard = TicketType.create("Standard", 15_000, 100);
        OutboxMessage message = mapper.map(new DomainEvent.Published(eventId, "org-1", "Gnawa Night", "Theatre",
                "Rabat", "music", Instant.parse("2026-03-01T20:00:00Z"), List.of(standard), now));

        assertEquals(MessageTypes.EVENT_PUBLISHED, message.messageType());
        assertEquals(MessageTypes.ROUTING_EVENT_PUBLISHED, message.routingKey());
        assertEquals(eventId, message.aggregateId());

        JsonNode payload = JSON.readTree(message.payload());
        assertRequiredFields(MessageTypes.EVENT_PUBLISHED, payload);
        assertEquals(message.id().toString(), payload.get("eventId").asText());
        assertEquals(eventId.toString(), payload.get("catalogEventId").asText());
        assertEquals("2026-03-01T20:00:00Z", payload.get("startsAt").asText());
        JsonNode ticket = payload.get("ticketTypes").get(0);
        assertEquals(standard.id().toString(), ticket.get("ticketTypeId").asText());
        assertEquals(15_000, ticket.get("priceCents").asLong());
        assertEquals("MAD", ticket.get("currency").asText());
        assertEquals(100, ticket.get("capacity").asInt());
    }

    @Test
    void eventCancelledMatchesSchema() throws IOException {
        UUID eventId = UUID.randomUUID();
        OutboxMessage message = mapper.map(new DomainEvent.Cancelled(eventId, "Weather", now));

        assertEquals(MessageTypes.EVENT_CANCELLED, message.messageType());
        assertEquals(MessageTypes.ROUTING_EVENT_CANCELLED, message.routingKey());
        JsonNode payload = JSON.readTree(message.payload());
        assertRequiredFields(MessageTypes.EVENT_CANCELLED, payload);
        assertEquals("Weather", payload.get("reason").asText());
        assertEquals(1, payload.get("schemaVersion").asInt());
    }

    private static void assertRequiredFields(String type, JsonNode payload) throws IOException {
        try (InputStream in = MessageTypes.class.getResourceAsStream(MessageTypes.schemaPath(type))) {
            JsonNode schema = JSON.readTree(in);
            for (JsonNode field : schema.get("required")) {
                assertTrue(payload.hasNonNull(field.asText()), type + " must contain " + field.asText());
            }
            assertEquals(type, payload.get("messageType").asText());
            UUID.fromString(payload.get("eventId").asText());
            Instant.parse(payload.get("occurredAt").asText());
        }
    }
}
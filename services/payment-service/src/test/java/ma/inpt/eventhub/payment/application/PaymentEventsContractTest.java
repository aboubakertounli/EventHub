package ma.inpt.eventhub.payment.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import ma.inpt.eventhub.contracts.MessageTypes;
import ma.inpt.eventhub.payment.application.event.OutboundEvent;
import ma.inpt.eventhub.payment.application.event.PaymentEvents;
import ma.inpt.eventhub.payment.domain.PaymentAttempt;

/** Every published event must carry all the fields {@code required} by its JSON schema in {@code contracts}. */
class PaymentEventsContractTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

    @Test
    void completedPaymentMatchesSchema() throws Exception {
        PaymentAttempt a = PaymentAttempt.charge(UUID.randomUUID().toString(), 1000, "MAD", UUID.randomUUID(), NOW);
        a.complete("SIM-1", NOW);
        assertRequiredFieldsPresent(PaymentEvents.resultOf(UUID.randomUUID(), a, NOW));
    }

    @Test
    void declinedPaymentMatchesSchema() throws Exception {
        PaymentAttempt a = PaymentAttempt.charge(UUID.randomUUID().toString(), 1000, "MAD", UUID.randomUUID(), NOW);
        a.decline("PROVIDER_DECLINED", NOW);
        assertRequiredFieldsPresent(PaymentEvents.resultOf(UUID.randomUUID(), a, NOW));
    }

    @Test
    void unavailablePaymentMatchesSchema() throws Exception {
        PaymentAttempt a = PaymentAttempt.charge(UUID.randomUUID().toString(), 1000, "MAD", UUID.randomUUID(), NOW);
        a.markUnavailable("CIRCUIT_OPEN", NOW);
        assertRequiredFieldsPresent(PaymentEvents.resultOf(UUID.randomUUID(), a, NOW));
    }

    @Test
    void completedRefundMatchesSchema() throws Exception {
        PaymentAttempt payment = PaymentAttempt.charge(UUID.randomUUID().toString(), 1000, "MAD", UUID.randomUUID(), NOW);
        payment.complete("SIM-1", NOW);
        PaymentAttempt refund = PaymentAttempt.refund(payment, 1000, UUID.randomUUID(), NOW);
        refund.complete("SIM-R", NOW);
        assertRequiredFieldsPresent(PaymentEvents.resultOf(UUID.randomUUID(), refund, NOW));
    }

    private static void assertRequiredFieldsPresent(OutboundEvent event) throws Exception {
        Map<String, Object> wire = new LinkedHashMap<>();
        wire.put("messageType", event.messageType());
        wire.put("schemaVersion", MessageTypes.SCHEMA_VERSION);
        wire.put("eventId", event.eventId().toString());
        wire.put("occurredAt", event.occurredAt().toString());
        wire.putAll(event.payload());
        JsonNode json = MAPPER.valueToTree(wire);

        try (InputStream in = MessageTypes.class.getResourceAsStream(MessageTypes.schemaPath(event.messageType()))) {
            assertThat(in).as("schema for " + event.messageType()).isNotNull();
            JsonNode schema = MAPPER.readTree(in);
            for (JsonNode required : schema.get("required")) {
                assertThat(json.has(required.asText()))
                        .as(event.messageType() + " must contain " + required.asText())
                        .isTrue();
                assertThat(json.get(required.asText()).isNull()).isFalse();
            }
            assertThat(json.get("currency") == null || json.get("currency").asText().equals("MAD")).isTrue();
        }
    }
}
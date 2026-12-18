package ma.inpt.eventhub.qr.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;

import com.fasterxml.jackson.databind.ObjectMapper;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import ma.inpt.eventhub.qr.qr.GenerateTicketQrCodes;
import ma.inpt.eventhub.qr.qr.QrCodeGenerator;
import ma.inpt.eventhub.qr.qr.QrProperties;
import ma.inpt.eventhub.qr.storage.TicketImageStore;

class TicketsIssuedListenerTest {

    private final Map<String, byte[]> stored = new ConcurrentHashMap<>();
    private final TicketImageStore store = stored::put;
    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    private final TicketsIssuedListener listener = new TicketsIssuedListener(new ObjectMapper(),
            new GenerateTicketQrCodes(new QrCodeGenerator(new QrProperties(200, 2)), store), meters);

    private static Message json(String body) {
        return MessageBuilder.withBody(body.getBytes(StandardCharsets.UTF_8)).build();
    }

    @Test
    void storesOnePngPerTicketUnderTicketsSlashCodeDotPng() {
        listener.onMessage(json("""
                {"messageType":"TicketsIssued","schemaVersion":1,"eventId":"%s","occurredAt":"2026-01-01T10:00:00Z",
                 "orderId":"%s","catalogEventId":"%s","customerId":"c1",
                 "tickets":[{"ticketId":"%s","ticketTypeId":"%s","qrObjectKey":"tickets/AAA.png"},
                            {"ticketId":"%s","ticketTypeId":"%s","qrObjectKey":"tickets/BBB.png"}]}
                """.formatted(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID())));

        assertThat(stored).containsOnlyKeys("tickets/AAA.png", "tickets/BBB.png");
        assertThat(stored.get("tickets/AAA.png")).startsWith(0x89, 'P', 'N', 'G');
        assertThat(meters.get("ticket.qr.generated").counter().count()).isEqualTo(2.0);
    }

    @Test
    void redeliveryRewritesTheSameObjects() {
        String body = "{\"messageType\":\"TicketsIssued\",\"ticketCodes\":[\"AAA\"]}";
        listener.onMessage(json(body));
        byte[] first = stored.get("tickets/AAA.png");
        listener.onMessage(json(body));

        assertThat(stored).hasSize(1);
        assertThat(stored.get("tickets/AAA.png")).isEqualTo(first);
    }

    @Test
    void bookingStyleMessageIdentifiedByRoutingKeyIsAccepted() {
        listener.onMessage(MessageBuilder
                .withBody("{\"orderId\":\"o1\",\"ticketCodes\":[\"X1\"]}".getBytes(StandardCharsets.UTF_8))
                .setReceivedRoutingKey("ticket.issued").build());

        assertThat(stored).containsOnlyKeys("tickets/X1.png");
    }

    @Test
    void poisonMessagesAreRejectedWithoutRetry() {
        assertThatThrownBy(() -> listener.onMessage(json("nope"))).isInstanceOf(MalformedMessageException.class);
        assertThatThrownBy(() -> listener.onMessage(json("{\"messageType\":\"PaymentCompleted\"}")))
                .isInstanceOf(MalformedMessageException.class);
        assertThatThrownBy(() -> listener.onMessage(json("{\"messageType\":\"TicketsIssued\"}")))
                .isInstanceOf(MalformedMessageException.class);
        assertThat(stored).isEmpty();
    }

    @Test
    void storageFailuresPropagateSoTheBrokerRetries() {
        TicketsIssuedListener failing = new TicketsIssuedListener(new ObjectMapper(),
                new GenerateTicketQrCodes(new QrCodeGenerator(new QrProperties(200, 2)), (key, png) -> {
                    throw new IllegalStateException("MinIO down");
                }), meters);

        assertThatThrownBy(() -> failing.onMessage(json("{\"messageType\":\"TicketsIssued\",\"ticketCodes\":[\"A\"]}")))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("MinIO");
    }
}
package ma.inpt.eventhub.notification.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import ma.inpt.eventhub.notification.application.port.in.IngestNotificationEventsUseCase;
import ma.inpt.eventhub.notification.infrastructure.messaging.MalformedMessageException;
import ma.inpt.eventhub.notification.infrastructure.messaging.NotificationEventListener;

class NotificationEventListenerTest {

    private final List<Object> commands = new ArrayList<>();

    private final NotificationEventListener listener = new NotificationEventListener(
            new ObjectMapper().registerModule(new JavaTimeModule()), new IngestNotificationEventsUseCase() {
                @Override
                public void handle(TicketsIssuedCommand command) {
                    commands.add(command);
                }

                @Override
                public void handle(ReminderDueCommand command) {
                    commands.add(command);
                }

                @Override
                public void handle(EventCancelledCommand command) {
                    commands.add(command);
                }
            });

    private static Message json(String body) {
        return MessageBuilder.withBody(body.getBytes(StandardCharsets.UTF_8)).build();
    }

    @Test
    void ticketsIssuedUsesTheContractShape() {
        listener.onMessage(json("""
                {"messageType":"TicketsIssued","schemaVersion":1,"eventId":"%s","occurredAt":"2026-01-01T10:00:00Z",
                 "orderId":"%s","catalogEventId":"%s","customerId":"cust-1",
                 "tickets":[{"ticketId":"%s","ticketTypeId":"%s","qrObjectKey":"tickets/AAA.png"},
                            {"ticketId":"%s","ticketTypeId":"%s","qrObjectKey":"tickets/BBB.png"}]}
                """.formatted(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID())));

        assertThat(commands).singleElement().isInstanceOfSatisfying(
                IngestNotificationEventsUseCase.TicketsIssuedCommand.class, c -> {
                    assertThat(c.customerId()).isEqualTo("cust-1");
                    assertThat(c.ticketCount()).isEqualTo(2);
                    assertThat(c.qrObjectKeys()).containsExactly("tickets/AAA.png", "tickets/BBB.png");
                });
    }

    @Test
    void reminderAndCancellationAreMapped() {
        listener.onMessage(json("""
                {"messageType":"ReminderDue","eventId":"%s","orderId":"o1","customerId":"c1","catalogEventId":"e1",
                 "startsAt":"2026-02-01T10:00:00Z","remindAt":"2026-01-31T10:00:00Z"}
                """.formatted(UUID.randomUUID())));
        listener.onMessage(json("""
                {"messageType":"EventCancelled","eventId":"%s","catalogEventId":"e1","reason":"Venue closed",
                 "cancelledAt":"2026-01-01T10:00:00Z"}
                """.formatted(UUID.randomUUID())));

        assertThat(commands).hasSize(2);
    }

    @Test
    void poisonMessagesAreRejectedWithoutRetry() {
        assertThatThrownBy(() -> listener.onMessage(json("garbage"))).isInstanceOf(MalformedMessageException.class);
        assertThatThrownBy(() -> listener.onMessage(json("{\"messageType\":\"Nope\"}")))
                .isInstanceOf(MalformedMessageException.class);
        assertThatThrownBy(() -> listener.onMessage(json("{\"messageType\":\"EventCancelled\"}")))
                .isInstanceOf(MalformedMessageException.class);
        assertThatThrownBy(() -> listener.onMessage(json(
                "{\"messageType\":\"ReminderDue\",\"eventId\":\"" + UUID.randomUUID() + "\",\"orderId\":\"o\","
                        + "\"customerId\":\"c\",\"catalogEventId\":\"e\",\"startsAt\":\"not a date\"}")))
                .isInstanceOf(MalformedMessageException.class);
        assertThat(commands).isEmpty();
    }

    @Test
    void bookingStyleMessageWithoutEnvelopeIsAccepted() {
        UUID messageId = UUID.randomUUID();
        listener.onMessage(MessageBuilder
                .withBody(("{\"orderId\":\"o1\",\"catalogEventId\":\"e1\",\"ticketTypeId\":\"t1\","
                        + "\"attendeeId\":\"alice\",\"ticketCodes\":[\"AAA\",\"BBB\"]}").getBytes(StandardCharsets.UTF_8))
                .setMessageId(messageId.toString())
                .setReceivedRoutingKey("ticket.issued")
                .build());

        assertThat(commands).singleElement().isInstanceOfSatisfying(
                IngestNotificationEventsUseCase.TicketsIssuedCommand.class, c -> {
                    assertThat(c.eventId()).isEqualTo(messageId);
                    assertThat(c.customerId()).isEqualTo("alice");
                    assertThat(c.ticketCount()).isEqualTo(2);
                    assertThat(c.qrObjectKeys()).containsExactly("tickets/AAA.png", "tickets/BBB.png");
                });
    }
}
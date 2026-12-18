package ma.inpt.eventhub.payment.infrastructure;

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

import ma.inpt.eventhub.payment.application.UnprocessableRequestException;
import ma.inpt.eventhub.payment.application.port.in.RequestPaymentUseCase;
import ma.inpt.eventhub.payment.application.port.in.RequestRefundUseCase;
import ma.inpt.eventhub.payment.infrastructure.messaging.MalformedMessageException;
import ma.inpt.eventhub.payment.infrastructure.messaging.PaymentRequestListener;

class PaymentRequestListenerTest {

    private final List<RequestPaymentUseCase.RequestPaymentCommand> payments = new ArrayList<>();
    private final List<RequestRefundUseCase.RequestRefundCommand> refunds = new ArrayList<>();
    private boolean refundUnprocessable;

    private final PaymentRequestListener listener = new PaymentRequestListener(
            new ObjectMapper().registerModule(new JavaTimeModule()), payments::add, command -> {
                if (refundUnprocessable) {
                    throw new UnprocessableRequestException("nope");
                }
                refunds.add(command);
            });

    private static Message json(String body) {
        return MessageBuilder.withBody(body.getBytes(StandardCharsets.UTF_8)).build();
    }

    @Test
    void requestPaymentIsMappedToACommand() {
        UUID eventId = UUID.randomUUID();
        listener.onMessage(json("""
                {"messageType":"RequestPayment","schemaVersion":1,"eventId":"%s","occurredAt":"2026-01-01T10:00:00Z",
                 "orderId":"%s","customerId":"c1","amountCents":5000,"currency":"MAD","idempotencyKey":"k1","extra":1}
                """.formatted(eventId, UUID.randomUUID())));

        assertThat(payments).singleElement().satisfies(c -> {
            assertThat(c.eventId()).isEqualTo(eventId);
            assertThat(c.amountCents()).isEqualTo(5000);
            assertThat(c.idempotencyKey()).isEqualTo("k1");
        });
    }

    @Test
    void requestRefundIsMappedToACommand() {
        UUID paymentId = UUID.randomUUID();
        listener.onMessage(json("""
                {"messageType":"RequestRefund","schemaVersion":1,"eventId":"%s","occurredAt":"2026-01-01T10:00:00Z",
                 "orderId":"o1","paymentId":"%s","amountCents":100,"currency":"MAD","reason":"CANCELLED"}
                """.formatted(UUID.randomUUID(), paymentId)));

        assertThat(refunds).singleElement().satisfies(c -> assertThat(c.paymentId()).isEqualTo(paymentId));
    }

    @Test
    void poisonMessagesAreRejectedWithoutRetry() {
        assertThatThrownBy(() -> listener.onMessage(json("not json"))).isInstanceOf(MalformedMessageException.class);
        assertThatThrownBy(() -> listener.onMessage(json("{}"))).isInstanceOf(MalformedMessageException.class);
        assertThatThrownBy(() -> listener.onMessage(json("{\"messageType\":\"Whatever\"}")))
                .isInstanceOf(MalformedMessageException.class);
        assertThatThrownBy(() -> listener.onMessage(json(
                "{\"messageType\":\"RequestPayment\",\"eventId\":\"" + UUID.randomUUID() + "\",\"orderId\":\"o\"}")))
                .isInstanceOf(MalformedMessageException.class);
    }

    @Test
    void unprocessableRequestsAreRejectedWithoutRetry() {
        refundUnprocessable = true;
        assertThatThrownBy(() -> listener.onMessage(json("""
                {"messageType":"RequestRefund","eventId":"%s","orderId":"o1","paymentId":"%s",
                 "amountCents":100,"currency":"MAD","reason":"x"}
                """.formatted(UUID.randomUUID(), UUID.randomUUID()))))
                .isInstanceOf(MalformedMessageException.class);
    }

    @Test
    void messagesWithoutEnvelopeFieldsFallBackToAmqpMetadata() {
        UUID messageId = UUID.randomUUID();
        Message message = MessageBuilder
                .withBody("{\"orderId\":\"o1\",\"amountCents\":2500,\"currency\":\"MAD\",\"idempotencyKey\":\"o1\"}"
                        .getBytes(StandardCharsets.UTF_8))
                .setMessageId(messageId.toString())
                .setReceivedRoutingKey("request.payment")
                .build();

        listener.onMessage(message);

        assertThat(payments).singleElement().satisfies(c -> {
            assertThat(c.eventId()).isEqualTo(messageId);
            assertThat(c.orderId()).isEqualTo("o1");
        });
    }

    @Test
    void refundWithoutPaymentIdIsAccepted() {
        listener.onMessage(json("""
                {"messageType":"RequestRefund","orderId":"o1","amountCents":100,"currency":"MAD",
                 "idempotencyKey":"refund-o1","reason":"late-payment"}
                """));

        assertThat(refunds).singleElement().satisfies(c -> assertThat(c.paymentId()).isNull());
    }
}
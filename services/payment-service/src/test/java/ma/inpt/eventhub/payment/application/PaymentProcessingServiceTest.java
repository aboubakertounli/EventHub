package ma.inpt.eventhub.payment.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import ma.inpt.eventhub.contracts.MessageTypes;
import ma.inpt.eventhub.payment.application.InMemoryPorts.Attempts;
import ma.inpt.eventhub.payment.application.InMemoryPorts.DirectUnitOfWork;
import ma.inpt.eventhub.payment.application.InMemoryPorts.Outbox;
import ma.inpt.eventhub.payment.application.InMemoryPorts.Processed;
import ma.inpt.eventhub.payment.application.port.in.RequestPaymentUseCase.RequestPaymentCommand;
import ma.inpt.eventhub.payment.application.port.in.RequestRefundUseCase.RequestRefundCommand;
import ma.inpt.eventhub.payment.application.port.out.PaymentProviderPort;
import ma.inpt.eventhub.payment.application.port.out.ProviderOutcome;
import ma.inpt.eventhub.payment.domain.AttemptStatus;
import ma.inpt.eventhub.payment.domain.PaymentAttempt;

class PaymentProcessingServiceTest {

    private final Attempts attempts = new Attempts();
    private final Processed processed = new Processed();
    private final Outbox outbox = new Outbox();
    private final FakeProvider provider = new FakeProvider();
    private PaymentProcessingService service;

    @BeforeEach
    void setUp() {
        service = new PaymentProcessingService(attempts, processed, outbox, provider, new DirectUnitOfWork(),
                Clock.fixed(Instant.parse("2026-01-01T10:00:00Z"), ZoneOffset.UTC));
    }

    private static RequestPaymentCommand pay(UUID eventId, String orderId) {
        return new RequestPaymentCommand(eventId, orderId, "cust-1", 5000, "MAD", "idem-" + orderId);
    }

    @Test
    void completedPaymentPublishesPaymentCompleted() {
        provider.chargeOutcome = new ProviderOutcome.Completed("SIM-1");

        service.handle(pay(UUID.randomUUID(), "order-1"));

        assertThat(outbox.events).hasSize(1);
        var event = outbox.events.get(0);
        assertThat(event.messageType()).isEqualTo(MessageTypes.PAYMENT_COMPLETED);
        assertThat(event.routingKey()).isEqualTo("payment.completed");
        assertThat(event.payload()).containsEntry("orderId", "order-1").containsEntry("amountCents", 5000L)
                .containsEntry("currency", "MAD").containsEntry("providerRef", "SIM-1").containsKey("paymentId");
        assertThat(provider.charges).singleElement().satisfies(c -> assertThat(c.idempotencyKey())
                .isEqualTo("idem-order-1"));
    }

    @Test
    void declinedPaymentPublishesPaymentDeclined() {
        provider.chargeOutcome = new ProviderOutcome.Declined("PROVIDER_DECLINED");

        service.handle(pay(UUID.randomUUID(), "order-1"));

        assertThat(outbox.events).singleElement().satisfies(e -> {
            assertThat(e.messageType()).isEqualTo(MessageTypes.PAYMENT_DECLINED);
            assertThat(e.payload()).containsEntry("reason", "PROVIDER_DECLINED").containsKey("paymentId");
        });
    }

    @Test
    void unavailableProviderPublishesPaymentUnavailable() {
        provider.chargeOutcome = new ProviderOutcome.Unavailable("CIRCUIT_OPEN");

        service.handle(pay(UUID.randomUUID(), "order-1"));

        assertThat(outbox.events).singleElement().satisfies(e -> {
            assertThat(e.messageType()).isEqualTo(MessageTypes.PAYMENT_UNAVAILABLE);
            assertThat(e.payload()).containsEntry("reason", "CIRCUIT_OPEN").containsEntry("orderId", "order-1");
        });
        assertThat(attempts.byId.values()).singleElement()
                .satisfies(a -> assertThat(a.status()).isEqualTo(AttemptStatus.UNAVAILABLE));
    }

    @Test
    void adapterBugsAreReportedAsUnavailableInsteadOfHangingTheSaga() {
        provider.failWith = new IllegalStateException("boom");

        service.handle(pay(UUID.randomUUID(), "order-1"));

        assertThat(outbox.events).singleElement()
                .satisfies(e -> assertThat(e.messageType()).isEqualTo(MessageTypes.PAYMENT_UNAVAILABLE));
    }

    @Test
    void redeliveredRequestIsProcessedOnce() {
        provider.chargeOutcome = new ProviderOutcome.Completed("SIM-1");
        UUID eventId = UUID.randomUUID();

        service.handle(pay(eventId, "order-1"));
        service.handle(pay(eventId, "order-1"));

        assertThat(provider.charges).hasSize(1);
        assertThat(outbox.events).hasSize(1);
        assertThat(attempts.byId).hasSize(1);
    }

    @Test
    void crashedPendingAttemptIsResumedWithoutCreatingASecondAttempt() {
        UUID eventId = UUID.randomUUID();
        PaymentAttempt pending = PaymentAttempt.charge("order-1", 5000, "MAD", eventId,
                Instant.parse("2026-01-01T09:59:00Z"));
        attempts.insertIfAbsent(pending);
        provider.chargeOutcome = new ProviderOutcome.Completed("SIM-9");

        service.handle(pay(eventId, "order-1"));

        assertThat(attempts.byId).hasSize(1);
        assertThat(pending.status()).isEqualTo(AttemptStatus.COMPLETED);
        assertThat(outbox.events).singleElement()
                .satisfies(e -> assertThat(e.payload()).containsEntry("paymentId", pending.id().toString()));
    }

    @Test
    void secondRequestForAnAlreadyPaidOrderNeverChargesAgain() {
        provider.chargeOutcome = new ProviderOutcome.Completed("SIM-1");
        service.handle(pay(UUID.randomUUID(), "order-1"));
        String firstPaymentId = (String) outbox.events.get(0).payload().get("paymentId");

        service.handle(pay(UUID.randomUUID(), "order-1"));

        assertThat(provider.charges).hasSize(1);
        assertThat(outbox.events).hasSize(2);
        assertThat(outbox.events.get(1).payload()).containsEntry("paymentId", firstPaymentId);
        assertThat(outbox.events.get(1).eventId()).isNotEqualTo(outbox.events.get(0).eventId());
    }

    // ------------------------------------------------------------------ refunds

    private PaymentAttempt paidPayment() {
        provider.chargeOutcome = new ProviderOutcome.Completed("SIM-1");
        service.handle(pay(UUID.randomUUID(), "order-1"));
        outbox.events.clear();
        return attempts.byId.values().iterator().next();
    }

    @Test
    void refundOfCompletedPaymentPublishesRefundCompleted() {
        PaymentAttempt payment = paidPayment();
        provider.refundOutcome = new ProviderOutcome.Completed("SIM-R1");

        service.handle(new RequestRefundCommand(UUID.randomUUID(), "order-1", payment.id(), 5000, "MAD", "CANCELLED"));

        assertThat(outbox.events).singleElement().satisfies(e -> {
            assertThat(e.messageType()).isEqualTo(MessageTypes.REFUND_COMPLETED);
            assertThat(e.payload()).containsEntry("paymentId", payment.id().toString())
                    .containsEntry("orderId", "order-1").containsEntry("amountCents", 5000L)
                    .containsKey("refundId");
        });
        assertThat(provider.refunds).singleElement().satisfies(r -> assertThat(r.paymentProviderRef())
                .isEqualTo("SIM-1"));
    }

    @Test
    void refundIsIdempotentPerPayment() {
        PaymentAttempt payment = paidPayment();
        provider.refundOutcome = new ProviderOutcome.Completed("SIM-R1");

        service.handle(new RequestRefundCommand(UUID.randomUUID(), "order-1", payment.id(), 5000, "MAD", "A"));
        service.handle(new RequestRefundCommand(UUID.randomUUID(), "order-1", payment.id(), 5000, "MAD", "A"));

        assertThat(provider.refunds).hasSize(1);
        assertThat(outbox.events).hasSize(2);
        assertThat(outbox.events.get(1).payload().get("refundId")).isEqualTo(outbox.events.get(0).payload().get("refundId"));
    }

    @Test
    void refundOfUnknownPaymentOrWrongAmountIsUnprocessable() {
        PaymentAttempt payment = paidPayment();

        assertThatThrownBy(() -> service.handle(
                new RequestRefundCommand(UUID.randomUUID(), "order-1", UUID.randomUUID(), 100, "MAD", "x")))
                .isInstanceOf(UnprocessableRequestException.class);
        assertThatThrownBy(() -> service.handle(
                new RequestRefundCommand(UUID.randomUUID(), "order-1", payment.id(), 9999, "MAD", "x")))
                .isInstanceOf(UnprocessableRequestException.class);
        assertThatThrownBy(() -> service.handle(
                new RequestRefundCommand(UUID.randomUUID(), "other-order", payment.id(), 100, "MAD", "x")))
                .isInstanceOf(UnprocessableRequestException.class);
        assertThat(provider.refunds).isEmpty();
        assertThat(outbox.events).isEmpty();
    }

    @Test
    void refundWhileProviderUnavailableStaysPendingAndFailsTheMessage() {
        PaymentAttempt payment = paidPayment();
        provider.refundOutcome = new ProviderOutcome.Unavailable("PROVIDER_TIMEOUT");
        UUID eventId = UUID.randomUUID();
        RequestRefundCommand command = new RequestRefundCommand(eventId, "order-1", payment.id(), 5000, "MAD", "x");

        assertThatThrownBy(() -> service.handle(command)).isInstanceOf(ProviderUnavailableException.class);
        assertThat(processed.exists(eventId)).isFalse();
        assertThat(outbox.events).isEmpty();

        // redelivery after the provider recovered resumes the same attempt
        provider.refundOutcome = new ProviderOutcome.Completed("SIM-R2");
        service.handle(command);

        assertThat(attempts.byId.values().stream().filter(a -> a.kind() == ma.inpt.eventhub.payment.domain.AttemptKind.REFUND))
                .hasSize(1);
        assertThat(outbox.events).singleElement()
                .satisfies(e -> assertThat(e.messageType()).isEqualTo(MessageTypes.REFUND_COMPLETED));
    }


    @Test
    void refundWithoutPaymentIdTargetsTheCompletedPaymentOfTheOrder() {
        PaymentAttempt payment = paidPayment();
        provider.refundOutcome = new ProviderOutcome.Completed("SIM-R1");

        service.handle(new RequestRefundCommand(UUID.randomUUID(), "order-1", null, 5000, "MAD", "late-payment"));

        assertThat(outbox.events).singleElement()
                .satisfies(e -> assertThat(e.payload()).containsEntry("paymentId", payment.id().toString()));
    }
    // ------------------------------------------------------------------ fake

    static class FakeProvider implements PaymentProviderPort {
        ProviderOutcome chargeOutcome = new ProviderOutcome.Completed("SIM");
        ProviderOutcome refundOutcome = new ProviderOutcome.Completed("SIM-R");
        RuntimeException failWith;
        final List<ChargeRequest> charges = new ArrayList<>();
        final List<RefundRequest> refunds = new ArrayList<>();

        @Override
        public ProviderOutcome charge(ChargeRequest request) {
            charges.add(request);
            if (failWith != null) {
                throw failWith;
            }
            return chargeOutcome;
        }

        @Override
        public ProviderOutcome refund(RefundRequest request) {
            refunds.add(request);
            return refundOutcome;
        }
    }
}
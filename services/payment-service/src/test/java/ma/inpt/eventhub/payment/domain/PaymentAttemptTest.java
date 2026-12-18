package ma.inpt.eventhub.payment.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class PaymentAttemptTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

    private PaymentAttempt charge() {
        return PaymentAttempt.charge("order-1", 5000, "mad", UUID.randomUUID(), NOW);
    }

    @Test
    void newChargeIsPending() {
        PaymentAttempt a = charge();
        assertThat(a.status()).isEqualTo(AttemptStatus.PENDING);
        assertThat(a.currency()).isEqualTo("MAD");
        assertThat(a.paymentId()).isEqualTo(a.id());
    }

    @Test
    void completeRecordsProviderReference() {
        PaymentAttempt a = charge();
        a.complete("SIM-1", NOW.plusSeconds(1));
        assertThat(a.status()).isEqualTo(AttemptStatus.COMPLETED);
        assertThat(a.providerRef()).isEqualTo("SIM-1");
    }

    @Test
    void finalStatesAreTerminal() {
        PaymentAttempt a = charge();
        a.decline("insufficient funds", NOW);
        assertThatThrownBy(() -> a.complete("x", NOW)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> a.markUnavailable("x", NOW)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void refundReferencesTheCompletedPayment() {
        PaymentAttempt payment = charge();
        payment.complete("SIM-1", NOW);
        PaymentAttempt refund = PaymentAttempt.refund(payment, 2000, UUID.randomUUID(), NOW);
        assertThat(refund.kind()).isEqualTo(AttemptKind.REFUND);
        assertThat(refund.paymentId()).isEqualTo(payment.id());
        assertThat(refund.id()).isNotEqualTo(payment.id());
    }

    @Test
    void refundOfPendingPaymentOrAboveAmountIsRejected() {
        PaymentAttempt payment = charge();
        assertThatThrownBy(() -> PaymentAttempt.refund(payment, 100, UUID.randomUUID(), NOW))
                .isInstanceOf(IllegalArgumentException.class);
        payment.complete("SIM-1", NOW);
        assertThatThrownBy(() -> PaymentAttempt.refund(payment, 6000, UUID.randomUUID(), NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void invalidArgumentsAreRejected() {
        assertThatThrownBy(() -> PaymentAttempt.charge("", 100, "MAD", UUID.randomUUID(), NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PaymentAttempt.charge("o", 0, "MAD", UUID.randomUUID(), NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PaymentAttempt.charge("o", 10, "DH", UUID.randomUUID(), NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
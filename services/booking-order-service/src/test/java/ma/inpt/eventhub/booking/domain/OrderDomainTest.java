package ma.inpt.eventhub.booking.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import ma.inpt.eventhub.booking.domain.event.DomainEvent;
import ma.inpt.eventhub.booking.domain.event.SeatsHeld;
import ma.inpt.eventhub.booking.domain.exception.IllegalStateTransitionException;
import ma.inpt.eventhub.booking.domain.model.Money;
import ma.inpt.eventhub.booking.domain.model.Order;
import ma.inpt.eventhub.booking.domain.model.OrderFactory;
import ma.inpt.eventhub.booking.domain.model.OrderStatus;
import ma.inpt.eventhub.booking.domain.refund.AttendeeRefundPolicy;
import ma.inpt.eventhub.booking.domain.refund.OrganizerCancelRefundPolicy;
import ma.inpt.eventhub.booking.domain.refund.RefundPolicy;
import ma.inpt.eventhub.booking.domain.state.ExpiredState;
import ma.inpt.eventhub.booking.domain.state.FailedState;
import ma.inpt.eventhub.booking.domain.state.FulfilledState;
import ma.inpt.eventhub.booking.domain.state.HeldState;
import ma.inpt.eventhub.booking.domain.state.PaymentPendingState;
import ma.inpt.eventhub.booking.domain.state.RefundPendingState;
import ma.inpt.eventhub.booking.domain.state.RefundedState;

class OrderDomainTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

    // ---------------------------------------------------------------------
    // State pattern
    // ---------------------------------------------------------------------

    @Test
    void heldStateAllowsPayAndExpire() {
        HeldState held = new HeldState();
        assertThat(held.pay()).isEqualTo(OrderStatus.PAYMENT_PENDING);
        assertThat(held.expire()).isEqualTo(OrderStatus.EXPIRED);
        assertThatThrownBy(held::paymentAccepted).isInstanceOf(IllegalStateTransitionException.class);
        assertThatThrownBy(held::refundCompleted).isInstanceOf(IllegalStateTransitionException.class);
    }

    @Test
    void paymentPendingResolvesToFulfilledOrFailed() {
        PaymentPendingState pending = new PaymentPendingState();
        assertThat(pending.paymentAccepted()).isEqualTo(OrderStatus.FULFILLED);
        assertThat(pending.paymentDeclined()).isEqualTo(OrderStatus.FAILED);
        assertThatThrownBy(pending::pay).isInstanceOf(IllegalStateTransitionException.class);
        assertThatThrownBy(pending::expire).isInstanceOf(IllegalStateTransitionException.class);
    }

    @Test
    void fulfilledOnlyAllowsRefundRequest() {
        FulfilledState fulfilled = new FulfilledState();
        assertThat(fulfilled.requestRefund()).isEqualTo(OrderStatus.REFUND_PENDING);
        assertThatThrownBy(fulfilled::pay).isInstanceOf(IllegalStateTransitionException.class);
        assertThatThrownBy(fulfilled::paymentDeclined).isInstanceOf(IllegalStateTransitionException.class);
    }

    @Test
    void expiredAllowsLatePaymentIntoRefundPending() {
        ExpiredState expired = new ExpiredState();
        assertThat(expired.paymentAccepted()).isEqualTo(OrderStatus.REFUND_PENDING);
        assertThatThrownBy(expired::expire).isInstanceOf(IllegalStateTransitionException.class);
        assertThatThrownBy(expired::pay).isInstanceOf(IllegalStateTransitionException.class);
    }

    @Test
    void refundPendingCompletesToRefunded() {
        RefundPendingState refundPending = new RefundPendingState();
        assertThat(refundPending.refundCompleted()).isEqualTo(OrderStatus.REFUNDED);
        assertThatThrownBy(refundPending::pay).isInstanceOf(IllegalStateTransitionException.class);
    }

    @Test
    void terminalStatesRejectEverything() {
        for (var terminal : List.of(new FailedState(), new RefundedState())) {
            assertThatThrownBy(terminal::pay).isInstanceOf(IllegalStateTransitionException.class);
            assertThatThrownBy(terminal::paymentAccepted).isInstanceOf(IllegalStateTransitionException.class);
            assertThatThrownBy(terminal::expire).isInstanceOf(IllegalStateTransitionException.class);
            assertThatThrownBy(terminal::requestRefund).isInstanceOf(IllegalStateTransitionException.class);
            assertThatThrownBy(terminal::refundCompleted).isInstanceOf(IllegalStateTransitionException.class);
        }
    }

    // ---------------------------------------------------------------------
    // Aggregate: rebuild + command guards
    // ---------------------------------------------------------------------

    @Test
    void rebuildFromSeatsHeldYieldsHeldOrder() {
        Order order = OrderFactory.rebuild(List.of(seatsHeld()));
        assertThat(order.status()).isEqualTo(OrderStatus.HELD);
        assertThat(order.quantity()).isEqualTo(2);
        assertThat(order.total()).isEqualTo(Money.mad(10_000));
        assertThat(order.version()).isEqualTo(1);
    }

    @Test
    void happyPathTransitionsThroughFulfilled() {
        Order order = OrderFactory.rebuild(List.of(seatsHeld()));

        var requested = order.requestPayment(UUID.randomUUID(), NOW, "key");
        order.apply(requested);
        assertThat(order.status()).isEqualTo(OrderStatus.PAYMENT_PENDING);
        assertThat(requested.amountCents()).isEqualTo(10_000);

        var recorded = order.recordPayment(UUID.randomUUID(), NOW, "PRV-1");
        order.apply(recorded);
        assertThat(order.status()).isEqualTo(OrderStatus.FULFILLED);

        var issued = order.issueTickets(UUID.randomUUID(), NOW, List.of("TKT-1", "TKT-2"));
        order.apply(issued);
        assertThat(order.ticketCodes()).containsExactly("TKT-1", "TKT-2");
    }

    @Test
    void illegalTransitionThrows() {
        Order held = OrderFactory.rebuild(List.of(seatsHeld()));
        assertThatThrownBy(() -> held.declinePayment(UUID.randomUUID(), NOW, "x"))
                .isInstanceOf(IllegalStateTransitionException.class);
        assertThatThrownBy(() -> held.recordRefund(UUID.randomUUID(), NOW, "p", Money.mad(1), 1))
                .isInstanceOf(IllegalStateTransitionException.class);
    }

    @Test
    void declineReleasesIntoFailed() {
        Order order = OrderFactory.rebuild(List.of(seatsHeld()));
        order.apply(order.requestPayment(UUID.randomUUID(), NOW, "k"));
        var declined = order.declinePayment(UUID.randomUUID(), NOW, "insufficient-funds");
        order.apply(declined);
        assertThat(order.status()).isEqualTo(OrderStatus.FAILED);
    }

    @Test
    void latePaymentAfterExpiryMovesToRefundPending() {
        Order order = OrderFactory.rebuild(List.of(seatsHeld()));
        order.apply(order.expire(UUID.randomUUID(), NOW));
        assertThat(order.status()).isEqualTo(OrderStatus.EXPIRED);

        var late = order.recordLatePayment(UUID.randomUUID(), NOW, "PRV-9", Money.mad(10_000));
        order.apply(late);
        assertThat(order.status()).isEqualTo(OrderStatus.REFUND_PENDING);
    }

    // ---------------------------------------------------------------------
    // Refund policies
    // ---------------------------------------------------------------------

    @Test
    void attendeePolicyRefundsFullyWhenMoreThan48hBefore() {
        RefundPolicy policy = new AttendeeRefundPolicy();
        Instant startsAt = NOW.plus(Duration.ofHours(72));
        assertThat(policy.refundableAmount(Money.mad(10_000), NOW, startsAt))
                .isEqualTo(Money.mad(10_000));
    }

    @Test
    void attendeePolicyRefundsNothingWithin48h() {
        RefundPolicy policy = new AttendeeRefundPolicy();
        Instant startsAt = NOW.plus(Duration.ofHours(24));
        assertThat(policy.refundableAmount(Money.mad(10_000), NOW, startsAt))
                .isEqualTo(Money.zeroMad());
    }

    @Test
    void attendeePolicyExactly48hIsStillFull() {
        RefundPolicy policy = new AttendeeRefundPolicy();
        Instant startsAt = NOW.plus(Duration.ofHours(48));
        assertThat(policy.refundableAmount(Money.mad(10_000), NOW, startsAt))
                .isEqualTo(Money.mad(10_000));
    }

    @Test
    void organizerPolicyAlwaysRefundsFully() {
        RefundPolicy policy = new OrganizerCancelRefundPolicy();
        Instant startsAt = NOW.plus(Duration.ofMinutes(5));
        assertThat(policy.refundableAmount(Money.mad(10_000), NOW, startsAt))
                .isEqualTo(Money.mad(10_000));
    }

    private static DomainEvent seatsHeld() {
        return new SeatsHeld(UUID.randomUUID(), NOW, "ord-1", "att-1", "ev-1", "tt-1", 2, 5_000,
                "MAD", NOW.plus(Duration.ofMinutes(10)));
    }
}

package ma.inpt.eventhub.notification.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import ma.inpt.eventhub.notification.application.InMemoryPorts.Notifications;
import ma.inpt.eventhub.notification.application.port.out.NotificationProviderPort;
import ma.inpt.eventhub.notification.application.port.out.NotificationProviderPort.SendResult;
import ma.inpt.eventhub.notification.domain.Notification;
import ma.inpt.eventhub.notification.domain.NotificationKind;
import ma.inpt.eventhub.notification.domain.NotificationStatus;
import ma.inpt.eventhub.notification.domain.RetryPolicy;

class NotificationDispatchServiceTest {

    private static final Instant START = Instant.parse("2026-01-01T10:00:00Z");
    private static final RetryPolicy POLICY = new RetryPolicy(3, Duration.ofSeconds(10), 2.0, Duration.ofMinutes(1));

    private final Notifications notifications = new Notifications();
    private final MutableClock clock = new MutableClock(START);
    private final ScriptedProvider provider = new ScriptedProvider();
    private final NotificationDispatchService service = new NotificationDispatchService(notifications, provider,
            POLICY, clock, 10, Duration.ofSeconds(60));

    private Notification queue() {
        Notification n = Notification.create(UUID.randomUUID(), "TicketsIssued", NotificationKind.TICKETS_ISSUED,
                "alice", Map.of("orderId", "o1"), START);
        notifications.insertIfAbsent(n);
        return n;
    }

    @Test
    void successfulDeliveryMarksTheNotificationSent() {
        Notification n = queue();
        provider.results.add(new SendResult.Sent());

        assertThat(service.dispatchDue()).isEqualTo(1);

        assertThat(n.status()).isEqualTo(NotificationStatus.SENT);
        assertThat(provider.sent).singleElement().satisfies(m -> {
            assertThat(m.idempotencyKey()).isEqualTo(n.id().toString());
            assertThat(m.to()).isEqualTo("alice");
            assertThat(m.template()).isEqualTo("tickets-issued");
        });
        assertThat(notifications.attemptLog).containsExactly("1:SENT");
    }

    @Test
    void providerOutageKeepsRetryingWithBackoffUntilItRecovers() {
        Notification n = queue();
        provider.results.add(new SendResult.RetryableFailure("HTTP 503"));
        provider.results.add(new SendResult.RetryableFailure("HTTP 503"));
        provider.results.add(new SendResult.Sent());

        service.dispatchDue();
        assertThat(n.status()).isEqualTo(NotificationStatus.PENDING);
        assertThat(n.nextAttemptAt()).isEqualTo(START.plusSeconds(10));

        // not due yet: nothing happens
        assertThat(service.dispatchDue()).isZero();

        clock.set(START.plusSeconds(10));
        service.dispatchDue();
        assertThat(n.nextAttemptAt()).isEqualTo(START.plusSeconds(30));

        clock.set(START.plusSeconds(30));
        service.dispatchDue();
        assertThat(n.status()).isEqualTo(NotificationStatus.SENT);
        assertThat(n.attempts()).isEqualTo(3);
        assertThat(notifications.attemptLog).containsExactly("1:RETRY", "2:RETRY", "3:SENT");
    }

    @Test
    void notificationIsAbandonedAfterMaxAttempts() {
        Notification n = queue();
        for (int i = 0; i < 3; i++) {
            provider.results.add(new SendResult.RetryableFailure("HTTP 503"));
        }

        for (int i = 0; i < 3; i++) {
            clock.set(START.plus(Duration.ofMinutes(10L * i)));
            service.dispatchDue();
        }

        assertThat(n.status()).isEqualTo(NotificationStatus.ABANDONED);
        assertThat(n.attempts()).isEqualTo(3);
        assertThat(notifications.attemptLog).containsExactly("1:RETRY", "2:RETRY", "3:ABANDONED");
        clock.set(START.plus(Duration.ofHours(1)));
        assertThat(service.dispatchDue()).isZero();
    }

    @Test
    void providerRejectionIsNotRetried() {
        Notification n = queue();
        provider.results.add(new SendResult.PermanentFailure("HTTP 400"));

        service.dispatchDue();

        assertThat(n.status()).isEqualTo(NotificationStatus.ABANDONED);
        assertThat(n.attempts()).isEqualTo(1);
        assertThat(notifications.attemptLog).containsExactly("1:REJECTED");
    }

    @Test
    void unexpectedAdapterErrorsAreTreatedAsRetryable() {
        Notification n = queue();
        provider.failWith = new IllegalStateException("boom");

        service.dispatchDue();

        assertThat(n.status()).isEqualTo(NotificationStatus.PENDING);
        assertThat(n.lastError()).contains("boom");
    }

    static class ScriptedProvider implements NotificationProviderPort {
        final List<SendResult> results = new ArrayList<>();
        final List<Message> sent = new ArrayList<>();
        RuntimeException failWith;

        @Override
        public SendResult send(Message message) {
            sent.add(message);
            if (failWith != null) {
                throw failWith;
            }
            return results.remove(0);
        }
    }

    static class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        void set(Instant instant) {
            this.now = instant;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
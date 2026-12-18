package ma.inpt.eventhub.notification.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class NotificationTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");
    private static final RetryPolicy POLICY = new RetryPolicy(4, Duration.ofSeconds(1), 2.0, Duration.ofSeconds(5));

    private Notification pending() {
        return Notification.create(UUID.randomUUID(), "TicketsIssued", NotificationKind.TICKETS_ISSUED, "alice",
                Map.of("orderId", "o1"), NOW);
    }

    @Test
    void backoffGrowsExponentiallyAndIsCapped() {
        assertThat(POLICY.delayAfter(1)).isEqualTo(Duration.ofSeconds(1));
        assertThat(POLICY.delayAfter(2)).isEqualTo(Duration.ofSeconds(2));
        assertThat(POLICY.delayAfter(3)).isEqualTo(Duration.ofSeconds(4));
        assertThat(POLICY.delayAfter(4)).isEqualTo(Duration.ofSeconds(5));
    }

    @Test
    void sendingCountsTheAttempt() {
        Notification n = pending();
        n.markSent(NOW);
        assertThat(n.status()).isEqualTo(NotificationStatus.SENT);
        assertThat(n.attempts()).isEqualTo(1);
        assertThat(n.sentAt()).isEqualTo(NOW);
    }

    @Test
    void retryableFailuresReschedulesWithBackoffThenAbandonsAfterMaxAttempts() {
        Notification n = pending();

        n.recordRetryableFailure("HTTP 503", NOW, POLICY);
        assertThat(n.status()).isEqualTo(NotificationStatus.PENDING);
        assertThat(n.nextAttemptAt()).isEqualTo(NOW.plusSeconds(1));

        n.recordRetryableFailure("HTTP 503", NOW.plusSeconds(1), POLICY);
        assertThat(n.nextAttemptAt()).isEqualTo(NOW.plusSeconds(3));

        n.recordRetryableFailure("HTTP 503", NOW.plusSeconds(3), POLICY);
        assertThat(n.status()).isEqualTo(NotificationStatus.PENDING);

        n.recordRetryableFailure("HTTP 503", NOW.plusSeconds(7), POLICY);
        assertThat(n.status()).isEqualTo(NotificationStatus.ABANDONED);
        assertThat(n.attempts()).isEqualTo(4);
        assertThat(n.lastError()).isEqualTo("HTTP 503");
    }

    @Test
    void permanentFailureAbandonsImmediately() {
        Notification n = pending();
        n.abandon("HTTP 400", NOW);
        assertThat(n.status()).isEqualTo(NotificationStatus.ABANDONED);
        assertThat(n.attempts()).isEqualTo(1);
    }

    @Test
    void finalNotificationsCannotChange() {
        Notification n = pending();
        n.markSent(NOW);
        assertThatThrownBy(() -> n.recordRetryableFailure("x", NOW, POLICY)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> n.abandon("x", NOW)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void recipientIsRequired() {
        assertThatThrownBy(() -> Notification.create(UUID.randomUUID(), "t", NotificationKind.EVENT_REMINDER, " ",
                Map.of(), NOW)).isInstanceOf(IllegalArgumentException.class);
    }
}
package ma.inpt.eventhub.notification.application;

import java.time.Clock;
import java.time.Duration;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import ma.inpt.eventhub.notification.application.port.in.DispatchNotificationsUseCase;
import ma.inpt.eventhub.notification.application.port.out.NotificationProviderPort;
import ma.inpt.eventhub.notification.application.port.out.NotificationProviderPort.Message;
import ma.inpt.eventhub.notification.application.port.out.NotificationProviderPort.SendResult;
import ma.inpt.eventhub.notification.application.port.out.NotificationRepository;
import ma.inpt.eventhub.notification.domain.Notification;
import ma.inpt.eventhub.notification.domain.NotificationStatus;
import ma.inpt.eventhub.notification.domain.RetryPolicy;

/**
 * Delivers due notifications. A provider outage (HTTP 503...) keeps the notification PENDING with an exponentially
 * growing delay; after {@link RetryPolicy#maxAttempts()} attempts it is ABANDONED. The notification id is the
 * provider idempotency key, so re-sending after a crash never duplicates a message.
 */
public class NotificationDispatchService implements DispatchNotificationsUseCase {

    private static final Logger log = LoggerFactory.getLogger(NotificationDispatchService.class);

    private final NotificationRepository notifications;
    private final NotificationProviderPort provider;
    private final RetryPolicy retryPolicy;
    private final Clock clock;
    private final int batchSize;
    private final Duration lease;

    public NotificationDispatchService(NotificationRepository notifications, NotificationProviderPort provider,
                                       RetryPolicy retryPolicy, Clock clock, int batchSize, Duration lease) {
        this.notifications = notifications;
        this.provider = provider;
        this.retryPolicy = retryPolicy;
        this.clock = clock;
        this.batchSize = batchSize;
        this.lease = lease;
    }

    @Override
    public int dispatchDue() {
        List<Notification> claimed = notifications.claimDue(clock.instant(), batchSize, lease);
        for (Notification notification : claimed) {
            deliver(notification);
        }
        return claimed.size();
    }

    private void deliver(Notification n) {
        SendResult result;
        try {
            result = provider.send(new Message(n.recipient(), n.template(), n.id().toString(), n.payload()));
        } catch (RuntimeException e) {
            log.error("Unexpected notification provider adapter failure", e);
            result = new SendResult.RetryableFailure("ADAPTER_ERROR: " + e.getMessage());
        }
        var now = clock.instant();
        String outcome;
        String detail = null;
        switch (result) {
            case SendResult.Sent sent -> {
                n.markSent(now);
                outcome = "SENT";
            }
            case SendResult.RetryableFailure failure -> {
                n.recordRetryableFailure(failure.reason(), now, retryPolicy);
                outcome = n.status() == NotificationStatus.ABANDONED ? "ABANDONED" : "RETRY";
                detail = failure.reason();
            }
            case SendResult.PermanentFailure failure -> {
                n.abandon(failure.reason(), now);
                outcome = "REJECTED";
                detail = failure.reason();
            }
        }
        notifications.appendAttempt(n.id(), n.attempts(), outcome, detail, now);
        notifications.save(n);

        if (n.status() == NotificationStatus.ABANDONED) {
            log.warn("Notification {} to {} ABANDONED after {} attempt(s): {}", n.id(), n.recipient(),
                    n.attempts(), n.lastError());
        } else if (n.status() == NotificationStatus.PENDING) {
            log.info("Notification {} to {} not delivered (attempt {}), next attempt at {}: {}", n.id(),
                    n.recipient(), n.attempts(), n.nextAttemptAt(), n.lastError());
        } else {
            log.info("Notification {} ({}) sent to {} after {} attempt(s)", n.id(), n.template(), n.recipient(),
                    n.attempts());
        }
    }
}
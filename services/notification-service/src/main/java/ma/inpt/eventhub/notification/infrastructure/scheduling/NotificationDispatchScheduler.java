package ma.inpt.eventhub.notification.infrastructure.scheduling;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import ma.inpt.eventhub.notification.application.port.in.DispatchNotificationsUseCase;
import ma.inpt.eventhub.notification.infrastructure.config.ApplicationConfig.DispatchProperties;

/** Polls for due notifications; drains the backlog before sleeping again. */
@Component
public class NotificationDispatchScheduler {

    private static final Logger log = LoggerFactory.getLogger(NotificationDispatchScheduler.class);

    private final DispatchNotificationsUseCase dispatch;
    private final DispatchProperties properties;

    public NotificationDispatchScheduler(DispatchNotificationsUseCase dispatch, DispatchProperties properties) {
        this.dispatch = dispatch;
        this.properties = properties;
    }

    @Scheduled(fixedDelayString = "${eventhub.notification.dispatch.interval-ms:1000}")
    public void run() {
        try {
            int processed;
            do {
                processed = dispatch.dispatchDue();
            } while (processed >= properties.batchSize());
        } catch (RuntimeException e) {
            log.warn("Notification dispatch run failed: {}", e.toString());
        }
    }
}
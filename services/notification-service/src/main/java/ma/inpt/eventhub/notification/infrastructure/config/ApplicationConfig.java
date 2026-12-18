package ma.inpt.eventhub.notification.infrastructure.config;

import java.time.Clock;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import ma.inpt.eventhub.notification.application.NotificationDispatchService;
import ma.inpt.eventhub.notification.application.NotificationIngestService;
import ma.inpt.eventhub.notification.application.port.in.DispatchNotificationsUseCase;
import ma.inpt.eventhub.notification.application.port.in.IngestNotificationEventsUseCase;
import ma.inpt.eventhub.notification.application.port.out.NotificationProviderPort;
import ma.inpt.eventhub.notification.application.port.out.NotificationRepository;
import ma.inpt.eventhub.notification.application.port.out.ProcessedEventsPort;
import ma.inpt.eventhub.notification.application.port.out.TicketHolderRepository;
import ma.inpt.eventhub.notification.application.port.out.UnitOfWork;
import ma.inpt.eventhub.notification.domain.RetryPolicy;
import ma.inpt.eventhub.notification.infrastructure.provider.HttpNotificationProviderAdapter;
import ma.inpt.eventhub.notification.infrastructure.provider.NotificationProviderProperties;

/** Wires the (framework free) application layer to its adapters. */
@Configuration
@EnableScheduling
@EnableConfigurationProperties({NotificationProviderProperties.class, ApplicationConfig.RetryProperties.class,
        ApplicationConfig.DispatchProperties.class})
public class ApplicationConfig {

    @ConfigurationProperties("eventhub.notification.retry")
    public record RetryProperties(int maxAttempts, long initialDelayMs, double backoffMultiplier, long maxDelayMs) {
        public RetryProperties {
            if (maxAttempts <= 0) {
                maxAttempts = 8;
            }
            if (initialDelayMs <= 0) {
                initialDelayMs = 1000;
            }
            if (backoffMultiplier < 1) {
                backoffMultiplier = 2.0;
            }
            if (maxDelayMs <= 0) {
                maxDelayMs = 60_000;
            }
        }

        RetryPolicy toPolicy() {
            return new RetryPolicy(maxAttempts, Duration.ofMillis(initialDelayMs), backoffMultiplier,
                    Duration.ofMillis(maxDelayMs));
        }
    }

    @ConfigurationProperties("eventhub.notification.dispatch")
    public record DispatchProperties(long intervalMs, int batchSize, long leaseSeconds) {
        public DispatchProperties {
            if (intervalMs <= 0) {
                intervalMs = 1000;
            }
            if (batchSize <= 0) {
                batchSize = 20;
            }
            if (leaseSeconds <= 0) {
                leaseSeconds = 60;
            }
        }
    }

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    NotificationProviderPort notificationProviderPort(NotificationProviderProperties properties) {
        return new HttpNotificationProviderAdapter(properties);
    }

    @Bean
    IngestNotificationEventsUseCase ingestNotificationEventsUseCase(NotificationRepository notifications,
                                                                    TicketHolderRepository holders,
                                                                    ProcessedEventsPort processedEvents,
                                                                    UnitOfWork unitOfWork, Clock clock) {
        return new NotificationIngestService(notifications, holders, processedEvents, unitOfWork, clock);
    }

    @Bean
    DispatchNotificationsUseCase dispatchNotificationsUseCase(NotificationRepository notifications,
                                                              NotificationProviderPort provider,
                                                              RetryProperties retry, DispatchProperties dispatch,
                                                              Clock clock) {
        return new NotificationDispatchService(notifications, provider, retry.toPolicy(), clock,
                dispatch.batchSize(), Duration.ofSeconds(dispatch.leaseSeconds()));
    }
}
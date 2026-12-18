package ma.inpt.eventhub.catalog.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

@ConfigurationProperties("eventhub.outbox")
public record OutboxProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("50") int batchSize,
        @DefaultValue("500") long pollIntervalMs,
        @DefaultValue("5s") Duration confirmTimeout,
        @DefaultValue("eventhub.events") String exchange) {
}
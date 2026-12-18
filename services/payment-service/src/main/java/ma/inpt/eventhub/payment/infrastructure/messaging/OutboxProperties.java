package ma.inpt.eventhub.payment.infrastructure.messaging;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("eventhub.outbox")
public record OutboxProperties(long pollIntervalMs, int batchSize, long confirmTimeoutMs) {

    public OutboxProperties {
        if (pollIntervalMs <= 0) {
            pollIntervalMs = 500;
        }
        if (batchSize <= 0) {
            batchSize = 50;
        }
        if (confirmTimeoutMs <= 0) {
            confirmTimeoutMs = 5000;
        }
    }
}
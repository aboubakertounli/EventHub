package ma.inpt.eventhub.notification.infrastructure.messaging;

import org.springframework.boot.context.properties.ConfigurationProperties;

import ma.inpt.eventhub.contracts.MessageTypes;

@ConfigurationProperties("eventhub.messaging")
public record MessagingProperties(
        String exchange,
        String deadLetterExchange,
        String queue,
        int listenerMaxAttempts,
        long listenerInitialBackoffMs,
        double listenerBackoffMultiplier,
        long listenerMaxBackoffMs) {

    public MessagingProperties {
        if (exchange == null || exchange.isBlank()) {
            exchange = MessageTypes.INTEGRATION_EXCHANGE;
        }
        if (deadLetterExchange == null || deadLetterExchange.isBlank()) {
            deadLetterExchange = exchange + ".dlx";
        }
        if (queue == null || queue.isBlank()) {
            queue = "notification-service.events";
        }
        if (listenerMaxAttempts <= 0) {
            listenerMaxAttempts = 5;
        }
        if (listenerInitialBackoffMs <= 0) {
            listenerInitialBackoffMs = 500;
        }
        if (listenerBackoffMultiplier < 1) {
            listenerBackoffMultiplier = 2.0;
        }
        if (listenerMaxBackoffMs <= 0) {
            listenerMaxBackoffMs = 10_000;
        }
    }
}
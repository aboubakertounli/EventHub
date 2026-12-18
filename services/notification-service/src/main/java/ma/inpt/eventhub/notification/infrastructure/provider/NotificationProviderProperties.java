package ma.inpt.eventhub.notification.infrastructure.provider;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("eventhub.notification.provider")
public record NotificationProviderProperties(String url, int connectTimeoutMs, int timeoutMs) {

    public NotificationProviderProperties {
        if (url == null || url.isBlank()) {
            url = "http://localhost:8091";
        }
        if (connectTimeoutMs <= 0) {
            connectTimeoutMs = 1000;
        }
        if (timeoutMs <= 0) {
            timeoutMs = 3000;
        }
    }
}
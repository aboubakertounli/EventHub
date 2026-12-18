package ma.inpt.eventhub.payment.infrastructure.provider;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Provider client settings. {@code timeoutMs} is {@code PAYMENT_TIMEOUT_MS}: the maximum time to wait for a
 * provider response for a single attempt.
 */
@ConfigurationProperties("eventhub.payment.provider")
public record PaymentProviderProperties(
        String url,
        int timeoutMs,
        int connectTimeoutMs,
        Retry retry,
        CircuitBreaker circuitBreaker) {

    public PaymentProviderProperties {
        if (retry == null) {
            retry = new Retry(3, 200, 2.0);
        }
        if (circuitBreaker == null) {
            circuitBreaker = new CircuitBreaker(30, 5, 50, 20, 3);
        }
        if (timeoutMs <= 0) {
            timeoutMs = 2000;
        }
        if (connectTimeoutMs <= 0) {
            connectTimeoutMs = 1000;
        }
    }

    public record Retry(int maxAttempts, long initialBackoffMs, double backoffMultiplier) {}

    public record CircuitBreaker(int windowSeconds, int minimumCalls, float failureRateThreshold, int openSeconds,
                                 int halfOpenCalls) {}
}
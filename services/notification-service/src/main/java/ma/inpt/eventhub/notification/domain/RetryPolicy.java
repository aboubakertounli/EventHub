package ma.inpt.eventhub.notification.domain;

import java.time.Duration;

/**
 * Exponential backoff between delivery attempts.
 *
 * @param maxAttempts total number of delivery attempts before giving up
 */
public record RetryPolicy(int maxAttempts, Duration initialDelay, double multiplier, Duration maxDelay) {

    public RetryPolicy {
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("maxAttempts must be >= 1");
        }
        if (initialDelay.isNegative() || maxDelay.isNegative() || multiplier < 1) {
            throw new IllegalArgumentException("invalid backoff");
        }
    }

    /** Delay to wait after the given number of failed attempts (1 = first failure). */
    public Duration delayAfter(int failedAttempts) {
        double millis = initialDelay.toMillis() * Math.pow(multiplier, Math.max(0, failedAttempts - 1));
        return Duration.ofMillis((long) Math.min(millis, maxDelay.toMillis()));
    }

    public boolean exhausted(int attempts) {
        return attempts >= maxAttempts;
    }
}
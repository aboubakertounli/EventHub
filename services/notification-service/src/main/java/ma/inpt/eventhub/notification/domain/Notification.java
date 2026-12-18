package ma.inpt.eventhub.notification.domain;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * One message to deliver to one recipient, with its delivery state.
 *
 * <p>{@code PENDING -> SENT | ABANDONED}. Each delivery attempt is counted; a retryable failure schedules the next
 * attempt with exponential backoff until the {@link RetryPolicy} is exhausted, then the notification is abandoned.
 */
public final class Notification {

    private final UUID id;
    private final UUID sourceEventId;
    private final String sourceType;
    private final NotificationKind kind;
    private final String recipient;
    private final Map<String, Object> payload;
    private final Instant createdAt;

    private NotificationStatus status;
    private int attempts;
    private Instant nextAttemptAt;
    private String lastError;
    private Instant updatedAt;
    private Instant sentAt;

    private Notification(UUID id, UUID sourceEventId, String sourceType, NotificationKind kind, String recipient,
                         Map<String, Object> payload, NotificationStatus status, int attempts,
                         Instant nextAttemptAt, String lastError, Instant createdAt, Instant updatedAt,
                         Instant sentAt) {
        this.id = Objects.requireNonNull(id);
        this.sourceEventId = Objects.requireNonNull(sourceEventId);
        this.sourceType = Objects.requireNonNull(sourceType);
        this.kind = Objects.requireNonNull(kind);
        if (recipient == null || recipient.isBlank()) {
            throw new IllegalArgumentException("recipient is required");
        }
        this.recipient = recipient;
        this.payload = Map.copyOf(payload);
        this.status = Objects.requireNonNull(status);
        this.attempts = attempts;
        this.nextAttemptAt = Objects.requireNonNull(nextAttemptAt);
        this.lastError = lastError;
        this.createdAt = Objects.requireNonNull(createdAt);
        this.updatedAt = Objects.requireNonNull(updatedAt);
        this.sentAt = sentAt;
    }

    public static Notification create(UUID sourceEventId, String sourceType, NotificationKind kind, String recipient,
                                      Map<String, Object> payload, Instant now) {
        return new Notification(UUID.randomUUID(), sourceEventId, sourceType, kind, recipient, payload,
                NotificationStatus.PENDING, 0, now, null, now, now, null);
    }

    public static Notification restore(UUID id, UUID sourceEventId, String sourceType, NotificationKind kind,
                                       String recipient, Map<String, Object> payload, NotificationStatus status,
                                       int attempts, Instant nextAttemptAt, String lastError, Instant createdAt,
                                       Instant updatedAt, Instant sentAt) {
        return new Notification(id, sourceEventId, sourceType, kind, recipient, payload, status, attempts,
                nextAttemptAt, lastError, createdAt, updatedAt, sentAt);
    }

    public void markSent(Instant now) {
        requirePending();
        attempts++;
        status = NotificationStatus.SENT;
        lastError = null;
        sentAt = now;
        updatedAt = now;
    }

    /** Transient failure (provider down, timeout...): schedule the next attempt or abandon when exhausted. */
    public void recordRetryableFailure(String error, Instant now, RetryPolicy policy) {
        requirePending();
        attempts++;
        lastError = truncate(error);
        updatedAt = now;
        if (policy.exhausted(attempts)) {
            status = NotificationStatus.ABANDONED;
        } else {
            nextAttemptAt = now.plus(policy.delayAfter(attempts));
        }
    }

    /** Permanent failure (provider rejected the message): retrying cannot help. */
    public void abandon(String error, Instant now) {
        requirePending();
        attempts++;
        status = NotificationStatus.ABANDONED;
        lastError = truncate(error);
        updatedAt = now;
    }

    private void requirePending() {
        if (status.isFinal()) {
            throw new IllegalStateException("Notification " + id + " is already " + status);
        }
    }

    private static String truncate(String s) {
        if (s == null) {
            return null;
        }
        return s.length() <= 500 ? s : s.substring(0, 500);
    }

    public String template() { return kind.template(); }
    public UUID id() { return id; }
    public UUID sourceEventId() { return sourceEventId; }
    public String sourceType() { return sourceType; }
    public NotificationKind kind() { return kind; }
    public String recipient() { return recipient; }
    public Map<String, Object> payload() { return payload; }
    public NotificationStatus status() { return status; }
    public int attempts() { return attempts; }
    public Instant nextAttemptAt() { return nextAttemptAt; }
    public String lastError() { return lastError; }
    public Instant createdAt() { return createdAt; }
    public Instant updatedAt() { return updatedAt; }
    public Instant sentAt() { return sentAt; }
}
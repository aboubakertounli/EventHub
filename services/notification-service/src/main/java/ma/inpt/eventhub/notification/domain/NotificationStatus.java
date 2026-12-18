package ma.inpt.eventhub.notification.domain;

public enum NotificationStatus {
    /** Waiting for a (first or next) delivery attempt. */
    PENDING,
    /** Accepted by the provider. */
    SENT,
    /** Given up: too many failed attempts or the provider rejected the message for good. */
    ABANDONED;

    public boolean isFinal() {
        return this != PENDING;
    }
}
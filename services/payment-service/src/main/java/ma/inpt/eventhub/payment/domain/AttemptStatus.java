package ma.inpt.eventhub.payment.domain;

public enum AttemptStatus {
    /** Request accepted, provider outcome not known yet. */
    PENDING,
    /** Provider confirmed the charge / refund. */
    COMPLETED,
    /** Provider (or a business rule) refused the operation; retrying will not help. */
    DECLINED,
    /** Provider could not be reached (timeouts after retries, 5xx, circuit open). */
    UNAVAILABLE;

    public boolean isFinal() {
        return this != PENDING;
    }
}

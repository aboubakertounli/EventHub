package ma.inpt.eventhub.payment.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Aggregate tracking one interaction (charge or refund) with the payment provider.
 *
 * <p>State machine: {@code PENDING -> COMPLETED | DECLINED | UNAVAILABLE}. Final states are terminal.
 */
public final class PaymentAttempt {

    private final UUID id;
    private final AttemptKind kind;
    private final String orderId;
    private final UUID relatedPaymentId;
    private final long amountCents;
    private final String currency;
    private final UUID requestEventId;
    private final Instant createdAt;

    private AttemptStatus status;
    private String providerRef;
    private String failureReason;
    private Instant updatedAt;

    private PaymentAttempt(UUID id, AttemptKind kind, String orderId, UUID relatedPaymentId, long amountCents,
                           String currency, UUID requestEventId, AttemptStatus status, String providerRef,
                           String failureReason, Instant createdAt, Instant updatedAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.kind = Objects.requireNonNull(kind, "kind");
        if (orderId == null || orderId.isBlank()) {
            throw new IllegalArgumentException("orderId is required");
        }
        if (kind == AttemptKind.REFUND && relatedPaymentId == null) {
            throw new IllegalArgumentException("a refund must reference the payment it refunds");
        }
        if (amountCents <= 0) {
            throw new IllegalArgumentException("amountCents must be positive");
        }
        if (currency == null || !currency.matches("[A-Za-z]{3}")) {
            throw new IllegalArgumentException("currency must be a 3 letter ISO code");
        }
        this.orderId = orderId;
        this.relatedPaymentId = relatedPaymentId;
        this.amountCents = amountCents;
        this.currency = currency.toUpperCase();
        this.requestEventId = Objects.requireNonNull(requestEventId, "requestEventId");
        this.status = Objects.requireNonNull(status, "status");
        this.providerRef = providerRef;
        this.failureReason = failureReason;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
        this.updatedAt = Objects.requireNonNull(updatedAt, "updatedAt");
    }

    /** New PENDING charge for an inbound RequestPayment. */
    public static PaymentAttempt charge(String orderId, long amountCents, String currency, UUID requestEventId,
                                        Instant now) {
        return new PaymentAttempt(UUID.randomUUID(), AttemptKind.PAYMENT, orderId, null, amountCents, currency,
                requestEventId, AttemptStatus.PENDING, null, null, now, now);
    }

    /** New PENDING refund of an already completed payment. */
    public static PaymentAttempt refund(PaymentAttempt payment, long amountCents, UUID requestEventId, Instant now) {
        if (payment.kind != AttemptKind.PAYMENT || payment.status != AttemptStatus.COMPLETED) {
            throw new IllegalArgumentException("only a completed payment can be refunded");
        }
        if (amountCents > payment.amountCents) {
            throw new IllegalArgumentException("refund exceeds the paid amount");
        }
        return new PaymentAttempt(UUID.randomUUID(), AttemptKind.REFUND, payment.orderId, payment.id, amountCents,
                payment.currency, requestEventId, AttemptStatus.PENDING, null, null, now, now);
    }

    /** Rebuilds an attempt from persistence. */
    public static PaymentAttempt restore(UUID id, AttemptKind kind, String orderId, UUID relatedPaymentId,
                                         long amountCents, String currency, UUID requestEventId,
                                         AttemptStatus status, String providerRef, String failureReason,
                                         Instant createdAt, Instant updatedAt) {
        return new PaymentAttempt(id, kind, orderId, relatedPaymentId, amountCents, currency, requestEventId,
                status, providerRef, failureReason, createdAt, updatedAt);
    }

    public void complete(String providerRef, Instant now) {
        requirePending(AttemptStatus.COMPLETED);
        this.status = AttemptStatus.COMPLETED;
        this.providerRef = providerRef;
        this.updatedAt = now;
    }

    public void decline(String reason, Instant now) {
        requirePending(AttemptStatus.DECLINED);
        this.status = AttemptStatus.DECLINED;
        this.failureReason = truncate(reason);
        this.updatedAt = now;
    }

    public void markUnavailable(String reason, Instant now) {
        requirePending(AttemptStatus.UNAVAILABLE);
        this.status = AttemptStatus.UNAVAILABLE;
        this.failureReason = truncate(reason);
        this.updatedAt = now;
    }

    private void requirePending(AttemptStatus target) {
        if (status.isFinal()) {
            throw new IllegalStateException(
                    "Attempt %s is already %s, cannot move to %s".formatted(id, status, target));
        }
    }

    private static String truncate(String s) {
        if (s == null) {
            return null;
        }
        return s.length() <= 255 ? s : s.substring(0, 255);
    }

    /** The "paymentId" other services know: the attempt id of the charge, or the refunded charge for a refund. */
    public UUID paymentId() {
        return kind == AttemptKind.PAYMENT ? id : relatedPaymentId;
    }

    public UUID id() { return id; }
    public AttemptKind kind() { return kind; }
    public String orderId() { return orderId; }
    public UUID relatedPaymentId() { return relatedPaymentId; }
    public long amountCents() { return amountCents; }
    public String currency() { return currency; }
    public UUID requestEventId() { return requestEventId; }
    public AttemptStatus status() { return status; }
    public String providerRef() { return providerRef; }
    public String failureReason() { return failureReason; }
    public Instant createdAt() { return createdAt; }
    public Instant updatedAt() { return updatedAt; }
}
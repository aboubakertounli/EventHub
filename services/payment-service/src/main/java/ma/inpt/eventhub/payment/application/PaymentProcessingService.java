package ma.inpt.eventhub.payment.application;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import ma.inpt.eventhub.contracts.MessageTypes;
import ma.inpt.eventhub.payment.application.event.PaymentEvents;
import ma.inpt.eventhub.payment.application.port.in.RequestPaymentUseCase;
import ma.inpt.eventhub.payment.application.port.in.RequestRefundUseCase;
import ma.inpt.eventhub.payment.application.port.out.OutboxPort;
import ma.inpt.eventhub.payment.application.port.out.PaymentAttemptRepository;
import ma.inpt.eventhub.payment.application.port.out.PaymentProviderPort;
import ma.inpt.eventhub.payment.application.port.out.PaymentProviderPort.ChargeRequest;
import ma.inpt.eventhub.payment.application.port.out.PaymentProviderPort.RefundRequest;
import ma.inpt.eventhub.payment.application.port.out.ProcessedEventsPort;
import ma.inpt.eventhub.payment.application.port.out.ProviderOutcome;
import ma.inpt.eventhub.payment.application.port.out.UnitOfWork;
import ma.inpt.eventhub.payment.domain.AttemptKind;
import ma.inpt.eventhub.payment.domain.AttemptStatus;
import ma.inpt.eventhub.payment.domain.PaymentAttempt;

/**
 * Orchestrates payment and refund requests.
 *
 * <p>Processing is split in three steps so no database transaction is held while the (slow, retried) provider
 * call is running:
 * <ol>
 *   <li>transaction 1: dedupe + create the PENDING attempt (unique on the request event id),</li>
 *   <li>provider call, no transaction,</li>
 *   <li>transaction 2: mark the event processed, update the attempt and append the result to the outbox.</li>
 * </ol>
 * A crash between 2 and 3 leaves a PENDING attempt; the redelivered message resumes it, and the provider call is
 * idempotent thanks to the idempotency key.
 */
public class PaymentProcessingService implements RequestPaymentUseCase, RequestRefundUseCase {

    private static final Logger log = LoggerFactory.getLogger(PaymentProcessingService.class);

    private final PaymentAttemptRepository attempts;
    private final ProcessedEventsPort processedEvents;
    private final OutboxPort outbox;
    private final PaymentProviderPort provider;
    private final UnitOfWork unitOfWork;
    private final Clock clock;

    public PaymentProcessingService(PaymentAttemptRepository attempts, ProcessedEventsPort processedEvents,
                                    OutboxPort outbox, PaymentProviderPort provider, UnitOfWork unitOfWork,
                                    Clock clock) {
        this.attempts = attempts;
        this.processedEvents = processedEvents;
        this.outbox = outbox;
        this.provider = provider;
        this.unitOfWork = unitOfWork;
        this.clock = clock;
    }

    // ------------------------------------------------------------------ payment

    @Override
    public void handle(RequestPaymentCommand command) {
        if (processedEvents.exists(command.eventId())) {
            log.info("RequestPayment {} already processed, skipping", command.eventId());
            return;
        }
        Prepared prepared = unitOfWork.execute(() -> preparePayment(command));
        if (prepared.finished()) {
            return;
        }
        PaymentAttempt attempt = prepared.attempt();
        ProviderOutcome outcome = callProvider(() -> provider.charge(new ChargeRequest(
                attempt.orderId(), attempt.amountCents(), attempt.currency(), command.idempotencyKey())));
        unitOfWork.run(() -> conclude(command.eventId(), MessageTypes.REQUEST_PAYMENT, attempt, outcome));
    }

    private Prepared preparePayment(RequestPaymentCommand command) {
        Optional<PaymentAttempt> alreadyPaid = attempts.findCompletedPayment(command.orderId());
        if (alreadyPaid.isPresent()) {
            // Never debit twice for the same order: replay the original result.
            log.info("Order {} already paid, re-publishing result for request {}", command.orderId(),
                    command.eventId());
            republish(command.eventId(), MessageTypes.REQUEST_PAYMENT, alreadyPaid.get());
            return Prepared.done();
        }
        PaymentAttempt attempt = attempts.insertIfAbsent(PaymentAttempt.charge(command.orderId(),
                command.amountCents(), command.currency(), command.eventId(), clock.instant()));
        if (attempt.status().isFinal()) {
            republish(command.eventId(), MessageTypes.REQUEST_PAYMENT, attempt);
            return Prepared.done();
        }
        return Prepared.pending(attempt, null);
    }

    // ------------------------------------------------------------------ refund

    @Override
    public void handle(RequestRefundCommand command) {
        if (processedEvents.exists(command.eventId())) {
            log.info("RequestRefund {} already processed, skipping", command.eventId());
            return;
        }
        Prepared prepared = unitOfWork.execute(() -> prepareRefund(command));
        if (prepared.finished()) {
            return;
        }
        PaymentAttempt attempt = prepared.attempt();
        ProviderOutcome outcome = callProvider(() -> provider.refund(new RefundRequest(
                attempt.orderId(), prepared.paymentProviderRef(), attempt.amountCents(), attempt.currency(),
                "refund-" + attempt.paymentId())));
        if (outcome instanceof ProviderOutcome.Unavailable unavailable) {
            // The contracts define no "refund unavailable" message: keep the attempt PENDING and let the broker
            // retry / dead-letter the request. The provider call is idempotent, so a retry is safe.
            throw new ProviderUnavailableException("Refund of payment " + attempt.paymentId() + " postponed: "
                    + unavailable.reason());
        }
        unitOfWork.run(() -> conclude(command.eventId(), MessageTypes.REQUEST_REFUND, attempt, outcome));
    }

    private Prepared prepareRefund(RequestRefundCommand command) {
        Optional<PaymentAttempt> target = command.paymentId() != null
                ? attempts.findById(command.paymentId())
                : attempts.findCompletedPayment(command.orderId());
        PaymentAttempt payment = target
                .filter(p -> p.kind() == AttemptKind.PAYMENT)
                .orElseThrow(() -> new UnprocessableRequestException(command.paymentId() != null
                        ? "Unknown payment " + command.paymentId()
                        : "No completed payment for order " + command.orderId()));
        if (!payment.orderId().equals(command.orderId())) {
            throw new UnprocessableRequestException(
                    "Payment " + payment.id() + " does not belong to order " + command.orderId());
        }
        if (payment.status() != AttemptStatus.COMPLETED) {
            throw new UnprocessableRequestException("Payment " + payment.id() + " is " + payment.status()
                    + ", only completed payments can be refunded");
        }
        if (command.amountCents() <= 0 || command.amountCents() > payment.amountCents()) {
            throw new UnprocessableRequestException("Invalid refund amount " + command.amountCents());
        }
        if (!command.currency().equalsIgnoreCase(payment.currency())) {
            throw new UnprocessableRequestException("Refund currency does not match the payment currency");
        }
        Optional<PaymentAttempt> alreadyRefunded = attempts.findCompletedRefund(payment.id());
        if (alreadyRefunded.isPresent()) {
            log.info("Payment {} already refunded, re-publishing result for request {}", payment.id(),
                    command.eventId());
            republish(command.eventId(), MessageTypes.REQUEST_REFUND, alreadyRefunded.get());
            return Prepared.done();
        }
        PaymentAttempt attempt = attempts.insertIfAbsent(
                PaymentAttempt.refund(payment, command.amountCents(), command.eventId(), clock.instant()));
        if (attempt.status().isFinal()) {
            if (attempt.status() == AttemptStatus.COMPLETED) {
                republish(command.eventId(), MessageTypes.REQUEST_REFUND, attempt);
            } else {
                processedEvents.markProcessed(command.eventId(), MessageTypes.REQUEST_REFUND);
            }
            return Prepared.done();
        }
        return Prepared.pending(attempt, payment.providerRef());
    }

    // ------------------------------------------------------------------ shared

    /** Never lets a provider adapter bug leave the saga hanging: unexpected errors become "unavailable". */
    private ProviderOutcome callProvider(Supplier<ProviderOutcome> call) {
        try {
            return call.get();
        } catch (RuntimeException e) {
            log.error("Unexpected provider adapter failure", e);
            return new ProviderOutcome.Unavailable("PROVIDER_ERROR");
        }
    }

    /** Transaction 2: record the outcome and the result event atomically. */
    private void conclude(UUID requestEventId, String requestType, PaymentAttempt attempt, ProviderOutcome outcome) {
        if (!processedEvents.markProcessed(requestEventId, requestType)) {
            log.info("Request {} concluded concurrently by another consumer", requestEventId);
            return;
        }
        var now = clock.instant();
        switch (outcome) {
            case ProviderOutcome.Completed c -> attempt.complete(c.providerRef(), now);
            case ProviderOutcome.Declined d -> attempt.decline(d.reason(), now);
            case ProviderOutcome.Unavailable u -> attempt.markUnavailable(u.reason(), now);
        }
        attempts.save(attempt);
        if (attempt.kind() == AttemptKind.REFUND
                && attempt.status() != AttemptStatus.COMPLETED) {
            log.error("Refund {} of payment {} was {} by the provider ({}); no contract message exists for it",
                    attempt.id(), attempt.paymentId(), attempt.status(), attempt.failureReason());
            return;
        }
        outbox.append(PaymentEvents.resultOf(requestEventId, attempt, now));
        log.info("{} attempt {} for order {} -> {}", attempt.kind(), attempt.id(), attempt.orderId(),
                attempt.status());
    }

    private void republish(UUID requestEventId, String requestType, PaymentAttempt source) {
        if (processedEvents.markProcessed(requestEventId, requestType)) {
            outbox.append(PaymentEvents.resultOf(requestEventId, source, clock.instant()));
        }
    }

    private record Prepared(boolean finished, PaymentAttempt attempt, String paymentProviderRef) {
        static Prepared done() {
            return new Prepared(true, null, null);
        }

        static Prepared pending(PaymentAttempt attempt, String paymentProviderRef) {
            return new Prepared(false, attempt, paymentProviderRef);
        }
    }
}
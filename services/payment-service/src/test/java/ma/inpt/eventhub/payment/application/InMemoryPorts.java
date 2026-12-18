package ma.inpt.eventhub.payment.application;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import ma.inpt.eventhub.payment.application.event.OutboundEvent;
import ma.inpt.eventhub.payment.application.port.out.OutboxPort;
import ma.inpt.eventhub.payment.application.port.out.PaymentAttemptRepository;
import ma.inpt.eventhub.payment.application.port.out.ProcessedEventsPort;
import ma.inpt.eventhub.payment.application.port.out.UnitOfWork;
import ma.inpt.eventhub.payment.domain.AttemptKind;
import ma.inpt.eventhub.payment.domain.AttemptStatus;
import ma.inpt.eventhub.payment.domain.PaymentAttempt;

/** In-memory test doubles for the outbound ports. */
final class InMemoryPorts {

    private InMemoryPorts() {}

    static class Attempts implements PaymentAttemptRepository {
        final Map<UUID, PaymentAttempt> byId = new LinkedHashMap<>();

        @Override
        public PaymentAttempt insertIfAbsent(PaymentAttempt attempt) {
            return byId.values().stream().filter(a -> a.requestEventId().equals(attempt.requestEventId()))
                    .findFirst().orElseGet(() -> {
                        byId.put(attempt.id(), attempt);
                        return attempt;
                    });
        }

        @Override
        public void save(PaymentAttempt attempt) {
            byId.put(attempt.id(), attempt);
        }

        @Override
        public Optional<PaymentAttempt> findById(UUID id) {
            return Optional.ofNullable(byId.get(id));
        }

        @Override
        public Optional<PaymentAttempt> findCompletedPayment(String orderId) {
            return byId.values().stream().filter(a -> a.kind() == AttemptKind.PAYMENT
                    && a.status() == AttemptStatus.COMPLETED && a.orderId().equals(orderId)).findFirst();
        }

        @Override
        public Optional<PaymentAttempt> findCompletedRefund(UUID paymentId) {
            return byId.values().stream().filter(a -> a.kind() == AttemptKind.REFUND
                    && a.status() == AttemptStatus.COMPLETED && paymentId.equals(a.relatedPaymentId())).findFirst();
        }
    }

    static class Processed implements ProcessedEventsPort {
        final Set<UUID> ids = new HashSet<>();

        @Override
        public boolean exists(UUID eventId) {
            return ids.contains(eventId);
        }

        @Override
        public boolean markProcessed(UUID eventId, String messageType) {
            return ids.add(eventId);
        }
    }

    static class Outbox implements OutboxPort {
        final List<OutboundEvent> events = new ArrayList<>();

        @Override
        public void append(OutboundEvent event) {
            events.add(event);
        }
    }

    static class DirectUnitOfWork implements UnitOfWork {
        @Override
        public <T> T execute(Supplier<T> work) {
            return work.get();
        }
    }
}
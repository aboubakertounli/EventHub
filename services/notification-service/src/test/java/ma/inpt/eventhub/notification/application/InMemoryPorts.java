package ma.inpt.eventhub.notification.application;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import ma.inpt.eventhub.notification.application.port.out.NotificationRepository;
import ma.inpt.eventhub.notification.application.port.out.ProcessedEventsPort;
import ma.inpt.eventhub.notification.application.port.out.TicketHolderRepository;
import ma.inpt.eventhub.notification.application.port.out.UnitOfWork;
import ma.inpt.eventhub.notification.domain.Notification;
import ma.inpt.eventhub.notification.domain.NotificationStatus;

final class InMemoryPorts {

    private InMemoryPorts() {}

    static class Notifications implements NotificationRepository {
        final Map<UUID, Notification> byId = new LinkedHashMap<>();
        final List<String> attemptLog = new ArrayList<>();

        @Override
        public boolean insertIfAbsent(Notification n) {
            boolean exists = byId.values().stream().anyMatch(
                    o -> o.sourceEventId().equals(n.sourceEventId()) && o.recipient().equals(n.recipient()));
            if (exists) {
                return false;
            }
            byId.put(n.id(), n);
            return true;
        }

        @Override
        public void save(Notification n) {
            byId.put(n.id(), n);
        }

        @Override
        public void appendAttempt(UUID id, int attemptNo, String outcome, String detail, Instant at) {
            attemptLog.add(attemptNo + ":" + outcome);
        }

        @Override
        public Optional<Notification> findById(UUID id) {
            return Optional.ofNullable(byId.get(id));
        }

        @Override
        public List<Notification> claimDue(Instant now, int limit, Duration lease) {
            return byId.values().stream()
                    .filter(n -> n.status() == NotificationStatus.PENDING && !n.nextAttemptAt().isAfter(now))
                    .limit(limit).toList();
        }
    }

    static class Holders implements TicketHolderRepository {
        final Map<String, Set<Holder>> byEvent = new LinkedHashMap<>();

        @Override
        public void register(String catalogEventId, Holder holder) {
            byEvent.computeIfAbsent(catalogEventId, k -> new java.util.LinkedHashSet<>()).add(holder);
        }

        @Override
        public List<Holder> findByCatalogEvent(String catalogEventId) {
            return new ArrayList<>(byEvent.getOrDefault(catalogEventId, Set.of()));
        }
    }

    static class Processed implements ProcessedEventsPort {
        final Set<UUID> ids = new HashSet<>();

        @Override
        public boolean markProcessed(UUID eventId, String messageType) {
            return ids.add(eventId);
        }
    }

    static class DirectUnitOfWork implements UnitOfWork {
        @Override
        public <T> T execute(Supplier<T> work) {
            return work.get();
        }
    }
}
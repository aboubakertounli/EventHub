package ma.inpt.eventhub.catalog.application;

import ma.inpt.eventhub.catalog.application.port.ClockPort;
import ma.inpt.eventhub.catalog.application.port.EventPublisher;
import ma.inpt.eventhub.catalog.application.port.EventRepository;
import ma.inpt.eventhub.catalog.application.port.TransactionPort;
import ma.inpt.eventhub.catalog.domain.DomainEvent;
import ma.inpt.eventhub.catalog.domain.Event;
import ma.inpt.eventhub.catalog.domain.EventStatus;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/** In-memory test doubles for the application ports. */
final class FakeAdapters {

    private FakeAdapters() {
    }

    static final class InMemoryEventRepository implements EventRepository {
        final Map<UUID, Event> store = new LinkedHashMap<>();

        @Override
        public Optional<Event> findById(UUID id) {
            return Optional.ofNullable(store.get(id));
        }

        @Override
        public Event save(Event event) {
            Event saved = event.withVersion(event.version() + 1);
            store.put(saved.id(), saved);
            return saved;
        }

        @Override
        public void delete(UUID id) {
            store.remove(id);
        }

        @Override
        public List<Event> searchPublished(SearchCriteria c) {
            return store.values().stream()
                    .filter(e -> e.status() == EventStatus.PUBLISHED)
                    .filter(e -> c.keyword() == null || e.title().toLowerCase().contains(c.keyword().toLowerCase()))
                    .filter(e -> c.city() == null || c.city().equalsIgnoreCase(e.city()))
                    .filter(e -> c.category() == null || c.category().equalsIgnoreCase(e.category()))
                    .filter(e -> c.date() == null
                            || e.startsAt().atOffset(ZoneOffset.UTC).toLocalDate().equals(c.date()))
                    .toList();
        }

        @Override
        public List<Event> findByOrganizerId(String organizerId) {
            return store.values().stream()
                    .filter(e -> organizerId.equals(e.organizerId()))
                    .toList();
        }

        @Override
        public List<Event> findByStatus(EventStatus status) {
            return store.values().stream()
                    .filter(e -> status == null || e.status() == status)
                    .toList();
        }
    }

    static final class RecordingPublisher implements EventPublisher {
        final List<DomainEvent> published = new ArrayList<>();

        @Override
        public void publish(DomainEvent event) {
            published.add(event);
        }
    }

    static final class MutableClock implements ClockPort {
        Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        @Override
        public Instant now() {
            return now;
        }
    }

    static final class DirectTransactions implements TransactionPort {
        @Override
        public <T> T execute(Supplier<T> work) {
            return work.get();
        }
    }
}
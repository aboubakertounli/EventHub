package ma.inpt.eventhub.catalog.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Event aggregate root.
 *
 * <pre>
 *   DRAFT --submit--> SUBMITTED --approve--> PUBLISHED --suspend--> SUSPENDED
 *                         |  \__suspend__________^  |                  |
 *                         |                         +---approve--------+
 *   (any non-cancelled) --cancel--> CANCELLED
 * </pre>
 *
 * Pure Java: no framework dependency. Decisions other contexts must know about are collected as
 * {@link DomainEvent}s and retrieved with {@link #pullDomainEvents()}.
 */
public final class Event {

    public static final int MAX_TITLE_LENGTH = 200;

    private final UUID id;
    private final String organizerId;
    private String title;
    private String description;
    private String venue;
    private String city;
    private String category;
    private Instant startsAt;
    private EventStatus status;
    private List<TicketType> ticketTypes;
    private final Instant createdAt;
    /** First time the event became PUBLISHED; downstream services only know events with this set. */
    private Instant publishedAt;
    private final long version;

    private final List<DomainEvent> domainEvents = new ArrayList<>();

    private Event(UUID id, String organizerId, String title, String description, String venue, String city,
                  String category, Instant startsAt, EventStatus status, List<TicketType> ticketTypes,
                  Instant createdAt, Instant publishedAt, long version) {
        this.id = requireNonNull(id, "id");
        if (organizerId == null || organizerId.isBlank()) {
            throw new InvalidEventException("Organizer is required");
        }
        this.organizerId = organizerId;
        this.title = checkTitle(title);
        this.description = blankToNull(description);
        this.venue = blankToNull(venue);
        this.city = blankToNull(city);
        this.category = blankToNull(category);
        this.startsAt = startsAt;
        this.status = requireNonNull(status, "status");
        this.ticketTypes = List.copyOf(ticketTypes == null ? List.of() : ticketTypes);
        this.createdAt = requireNonNull(createdAt, "createdAt");
        this.publishedAt = publishedAt;
        this.version = version;
    }

    // ---------------------------------------------------------------- factories

    /** Creates a new DRAFT. Only the title is mandatory at this stage. */
    public static Event createDraft(UUID id, String organizerId, String title, String description, String venue,
                                    String city, String category, Instant startsAt, List<TicketType> ticketTypes,
                                    Instant now) {
        Event event = new Event(id, organizerId, title, description, venue, city, category, startsAt,
                EventStatus.DRAFT, ticketTypes, requireNonNull(now, "now"), null, 0);
        event.checkTicketTypeNames(event.ticketTypes);
        return event;
    }

    /** Rebuilds an aggregate from persisted state (no validation of lifecycle rules, no domain events). */
    public static Event rehydrate(UUID id, String organizerId, String title, String description, String venue,
                                  String city, String category, Instant startsAt, EventStatus status,
                                  List<TicketType> ticketTypes, Instant createdAt, Instant publishedAt,
                                  long version) {
        return new Event(id, organizerId, title, description, venue, city, category, startsAt, status,
                ticketTypes, createdAt, publishedAt, version);
    }

    /** Copy of this aggregate carrying a different persistence version (used by repositories after a save). */
    public Event withVersion(long newVersion) {
        return new Event(id, organizerId, title, description, venue, city, category, startsAt, status,
                ticketTypes, createdAt, publishedAt, newVersion);
    }

    // ---------------------------------------------------------------- behaviour

    /** Updates a DRAFT. {@code null} fields of the update are left unchanged. */
    public void update(EventUpdate changes) {
        requireStatus(EventStatus.DRAFT, "Only a DRAFT event can be updated");
        if (changes.title() != null) {
            this.title = checkTitle(changes.title());
        }
        if (changes.description() != null) {
            this.description = blankToNull(changes.description());
        }
        if (changes.venue() != null) {
            this.venue = blankToNull(changes.venue());
        }
        if (changes.city() != null) {
            this.city = blankToNull(changes.city());
        }
        if (changes.category() != null) {
            this.category = blankToNull(changes.category());
        }
        if (changes.startsAt() != null) {
            this.startsAt = changes.startsAt();
        }
        if (changes.ticketTypes() != null) {
            checkTicketTypeNames(changes.ticketTypes());
            this.ticketTypes = List.copyOf(changes.ticketTypes());
        }
    }

    /** Organizer asks for review: DRAFT -> SUBMITTED. The event must already be publishable. */
    public void submit(Instant now) {
        requireStatus(EventStatus.DRAFT, "Only a DRAFT event can be submitted");
        ensurePublishable(now);
        this.status = EventStatus.SUBMITTED;
    }

    /**
     * Admin approval: SUBMITTED (or a SUSPENDED event being reinstated) -> PUBLISHED.
     * Records {@link DomainEvent.Published} the first time the event is published.
     */
    public void approve(Instant now) {
        if (status != EventStatus.SUBMITTED && status != EventStatus.SUSPENDED) {
            throw new InvalidEventStateException(status,
                    "Only a SUBMITTED or SUSPENDED event can be approved (was " + status + ")");
        }
        ensurePublishable(now);
        this.status = EventStatus.PUBLISHED;
        if (publishedAt == null) {
            this.publishedAt = now;
            domainEvents.add(new DomainEvent.Published(id, organizerId, title, venue, city, category, startsAt,
                    ticketTypes, now));
        }
    }

    /** Admin suspension: SUBMITTED or PUBLISHED -> SUSPENDED (hidden from search, not editable). */
    public void suspend() {
        if (status != EventStatus.SUBMITTED && status != EventStatus.PUBLISHED) {
            throw new InvalidEventStateException(status,
                    "Only a SUBMITTED or PUBLISHED event can be suspended (was " + status + ")");
        }
        this.status = EventStatus.SUSPENDED;
    }

    /**
     * Cancels the event. Refused when tickets were already sold ({@code hasSales}); the catalog cannot refund,
     * so such events must be handled by the booking side first. Records {@link DomainEvent.Cancelled} when the
     * event had been published, because only then does anyone downstream know about it.
     */
    public void cancel(boolean hasSales, String reason, Instant now) {
        if (status == EventStatus.CANCELLED) {
            throw new InvalidEventStateException(status, "Event is already cancelled");
        }
        if (hasSales) {
            throw new EventHasSalesException(id);
        }
        this.status = EventStatus.CANCELLED;
        if (publishedAt != null) {
            domainEvents.add(new DomainEvent.Cancelled(id, reason == null || reason.isBlank()
                    ? "Cancelled by organizer" : reason.strip(), now));
        }
    }

    /** True when the event never left the catalog: not visible downstream, so it can simply be deleted. */
    public boolean isRemovable() {
        return publishedAt == null && (status == EventStatus.SUBMITTED || status == EventStatus.SUSPENDED);
    }

    public void ensureRemovable() {
        if (!isRemovable()) {
            throw new InvalidEventStateException(status,
                    "Only a SUBMITTED or SUSPENDED event that was never published can be removed (was " + status
                            + (publishedAt != null ? ", previously published" : "") + ")");
        }
    }

    /** Invariants an event must satisfy to be reviewed and sold. */
    public void ensurePublishable(Instant now) {
        List<String> problems = new ArrayList<>();
        if (venue == null) {
            problems.add("venue is required");
        }
        if (city == null) {
            problems.add("city is required");
        }
        if (category == null) {
            problems.add("category is required");
        }
        if (startsAt == null) {
            problems.add("startsAt is required");
        } else if (!startsAt.isAfter(now)) {
            problems.add("startsAt must be in the future");
        }
        if (ticketTypes.isEmpty()) {
            problems.add("at least one ticket type is required");
        }
        if (!problems.isEmpty()) {
            throw new InvalidEventException("Event is not publishable: " + String.join(", ", problems));
        }
    }

    public List<DomainEvent> pullDomainEvents() {
        List<DomainEvent> pulled = List.copyOf(domainEvents);
        domainEvents.clear();
        return pulled;
    }

    public boolean isOwnedBy(String userId) {
        return organizerId.equals(userId);
    }

    public int totalCapacity() {
        return ticketTypes.stream().mapToInt(TicketType::capacity).sum();
    }

    // ---------------------------------------------------------------- accessors

    public UUID id() {
        return id;
    }

    public String organizerId() {
        return organizerId;
    }

    public String title() {
        return title;
    }

    public String description() {
        return description;
    }

    public String venue() {
        return venue;
    }

    public String city() {
        return city;
    }

    public String category() {
        return category;
    }

    public Instant startsAt() {
        return startsAt;
    }

    public EventStatus status() {
        return status;
    }

    public List<TicketType> ticketTypes() {
        return ticketTypes;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant publishedAt() {
        return publishedAt;
    }

    public long version() {
        return version;
    }

    // ---------------------------------------------------------------- helpers

    private void requireStatus(EventStatus expected, String message) {
        if (status != expected) {
            throw new InvalidEventStateException(status, message + " (was " + status + ")");
        }
    }

    private void checkTicketTypeNames(List<TicketType> candidates) {
        Set<String> names = new HashSet<>();
        for (TicketType ticketType : candidates) {
            if (!names.add(ticketType.name().toLowerCase(Locale.ROOT))) {
                throw new InvalidEventException("Duplicate ticket type name: " + ticketType.name());
            }
        }
    }

    private static String checkTitle(String title) {
        if (title == null || title.isBlank()) {
            throw new InvalidEventException("Title is required");
        }
        String stripped = title.strip();
        if (stripped.length() > MAX_TITLE_LENGTH) {
            throw new InvalidEventException("Title must be at most " + MAX_TITLE_LENGTH + " characters");
        }
        return stripped;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static <T> T requireNonNull(T value, String field) {
        if (value == null) {
            throw new InvalidEventException(field + " is required");
        }
        return value;
    }
}

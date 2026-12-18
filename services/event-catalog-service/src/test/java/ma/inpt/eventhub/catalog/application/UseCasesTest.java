package ma.inpt.eventhub.catalog.application;

import ma.inpt.eventhub.catalog.application.FakeAdapters.DirectTransactions;
import ma.inpt.eventhub.catalog.application.FakeAdapters.InMemoryEventRepository;
import ma.inpt.eventhub.catalog.application.FakeAdapters.MutableClock;
import ma.inpt.eventhub.catalog.application.FakeAdapters.RecordingPublisher;
import ma.inpt.eventhub.catalog.application.usecase.CancelEvent;
import ma.inpt.eventhub.catalog.application.usecase.CreateEvent;
import ma.inpt.eventhub.catalog.application.usecase.DecideEvent;
import ma.inpt.eventhub.catalog.application.usecase.DecideEvent.Decision;
import ma.inpt.eventhub.catalog.application.usecase.DecideEvent.Outcome;
import ma.inpt.eventhub.catalog.application.usecase.GetEvent;
import ma.inpt.eventhub.catalog.application.usecase.SearchEvents;
import ma.inpt.eventhub.catalog.application.usecase.SubmitEvent;
import ma.inpt.eventhub.catalog.application.usecase.UpdateEvent;
import ma.inpt.eventhub.catalog.domain.DomainEvent;
import ma.inpt.eventhub.catalog.domain.Event;
import ma.inpt.eventhub.catalog.domain.EventHasSalesException;
import ma.inpt.eventhub.catalog.domain.EventStatus;
import ma.inpt.eventhub.catalog.domain.InvalidEventStateException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UseCasesTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");
    private static final Instant STARTS = Instant.parse("2026-03-01T20:00:00Z");

    private final Actor organizer = new Actor("org-1", Set.of("organizer"));
    private final Actor otherOrganizer = new Actor("org-2", Set.of("organizer"));
    private final Actor admin = new Actor("admin-1", Set.of("admin"));

    private InMemoryEventRepository repository;
    private RecordingPublisher publisher;
    private CreateEvent createEvent;
    private UpdateEvent updateEvent;
    private SubmitEvent submitEvent;
    private CancelEvent cancelEvent;
    private DecideEvent decideEvent;
    private SearchEvents searchEvents;
    private GetEvent getEvent;

    @BeforeEach
    void setUp() {
        repository = new InMemoryEventRepository();
        publisher = new RecordingPublisher();
        MutableClock clock = new MutableClock(NOW);
        DirectTransactions tx = new DirectTransactions();
        createEvent = new CreateEvent(repository, clock, tx);
        updateEvent = new UpdateEvent(repository, tx);
        submitEvent = new SubmitEvent(repository, clock, tx);
        cancelEvent = new CancelEvent(repository, publisher, clock, tx);
        decideEvent = new DecideEvent(repository, publisher, clock, tx, cancelEvent);
        searchEvents = new SearchEvents(repository);
        getEvent = new GetEvent(repository);
    }

    private Event createComplete() {
        return createEvent.execute(new CreateEvent.Command(organizer, "Gnawa Night", "desc", "Theatre", "Rabat",
                "music", STARTS, List.of(new TicketTypeDraft("Standard", 15_000, 100))));
    }

    private Event createSubmitted() {
        Event event = createComplete();
        return submitEvent.execute(organizer, event.id());
    }

    private Event createPublished() {
        Event event = createSubmitted();
        decideEvent.execute(new DecideEvent.Command(admin, event.id(), Decision.APPROVE));
        return repository.findById(event.id()).orElseThrow();
    }

    // ------------------------------------------------------------ create / update / submit

    @Test
    void onlyOrganizersCreate() {
        assertThrows(ForbiddenOperationException.class, () -> createEvent.execute(new CreateEvent.Command(
                Actor.anonymous(), "T", null, null, null, null, null, null)));
        assertThrows(ForbiddenOperationException.class, () -> createEvent.execute(new CreateEvent.Command(
                admin, "T", null, null, null, null, null, null)));
        Event event = createComplete();
        assertEquals("org-1", event.organizerId());
        assertEquals(EventStatus.DRAFT, event.status());
        assertEquals(1, event.version());
    }

    @Test
    void updateRequiresOwnership() {
        Event event = createComplete();
        Event updated = updateEvent.execute(new UpdateEvent.Command(organizer, event.id(), "Renamed", null, null,
                null, null, null, null));
        assertEquals("Renamed", updated.title());
        assertThrows(ForbiddenOperationException.class, () -> updateEvent.execute(new UpdateEvent.Command(
                otherOrganizer, event.id(), "Hijack", null, null, null, null, null, null)));
        assertThrows(EventNotFoundException.class, () -> updateEvent.execute(new UpdateEvent.Command(organizer,
                UUID.randomUUID(), "x", null, null, null, null, null, null)));
    }

    @Test
    void submitRequiresOwnershipAndDraft() {
        Event event = createComplete();
        assertThrows(ForbiddenOperationException.class, () -> submitEvent.execute(otherOrganizer, event.id()));
        assertEquals(EventStatus.SUBMITTED, submitEvent.execute(organizer, event.id()).status());
        assertThrows(InvalidEventStateException.class, () -> submitEvent.execute(organizer, event.id()));
    }

    // ------------------------------------------------------------ decisions

    @Test
    void approvePublishesAndWritesEventPublishedOnce() {
        Event event = createSubmitted();
        DecideEvent.Result result = decideEvent.execute(new DecideEvent.Command(admin, event.id(),
                Decision.APPROVE));

        assertEquals(Outcome.APPROVED, result.outcome());
        assertEquals(EventStatus.PUBLISHED, result.event().status());
        assertEquals(1, publisher.published.size());
        DomainEvent.Published message = (DomainEvent.Published) publisher.published.getFirst();
        assertEquals(1, message.ticketTypes().size());
        assertEquals(100, message.ticketTypes().getFirst().capacity());
    }

    @Test
    void decisionsAreAdminOnly() {
        Event event = createSubmitted();
        assertThrows(ForbiddenOperationException.class,
                () -> decideEvent.execute(new DecideEvent.Command(organizer, event.id(), Decision.APPROVE)));
        assertTrue(publisher.published.isEmpty());
    }

    @Test
    void suspendHidesFromSearchWithoutAnnouncement() {
        Event event = createPublished();
        publisher.published.clear();

        DecideEvent.Result result = decideEvent.execute(new DecideEvent.Command(admin, event.id(),
                Decision.SUSPEND));

        assertEquals(Outcome.SUSPENDED, result.outcome());
        assertTrue(searchEvents.execute(new SearchEvents.Query(null, null, null, null, null, null)).isEmpty());
        assertTrue(publisher.published.isEmpty());
    }

    @Test
    void removeDeletesSubmittedEventThatWasNeverPublished() {
        Event event = createSubmitted();
        DecideEvent.Result result = decideEvent.execute(new DecideEvent.Command(admin, event.id(),
                Decision.REMOVE));

        assertEquals(Outcome.REMOVED, result.outcome());
        assertNull(result.event());
        assertTrue(repository.findById(event.id()).isEmpty());
        assertTrue(publisher.published.isEmpty());
    }

    @Test
    void removeOfPublishedEventFallsBackToCancelAndAnnouncesIt() {
        Event event = createPublished();
        publisher.published.clear();

        DecideEvent.Result result = decideEvent.execute(new DecideEvent.Command(admin, event.id(),
                Decision.REMOVE));

        assertEquals(Outcome.CANCELLED, result.outcome());
        assertEquals(EventStatus.CANCELLED, repository.findById(event.id()).orElseThrow().status());
        DomainEvent.Cancelled cancelled = (DomainEvent.Cancelled) publisher.published.getFirst();
        assertEquals(DecideEvent.REMOVED_REASON, cancelled.reason());
    }

    @Test
    void removeOfSuspendedPreviouslyPublishedEventCancelsInsteadOfDeleting() {
        Event event = createPublished();
        decideEvent.execute(new DecideEvent.Command(admin, event.id(), Decision.SUSPEND));
        publisher.published.clear();

        DecideEvent.Result result = decideEvent.execute(new DecideEvent.Command(admin, event.id(),
                Decision.REMOVE));

        assertEquals(Outcome.CANCELLED, result.outcome());
        assertEquals(1, publisher.published.size());
    }

    @Test
    void removeOfDraftIsRejected() {
        Event event = createComplete();
        assertThrows(InvalidEventStateException.class,
                () -> decideEvent.execute(new DecideEvent.Command(admin, event.id(), Decision.REMOVE)));
        assertTrue(repository.findById(event.id()).isPresent());
    }

    // ------------------------------------------------------------ cancel

    @Test
    void ownerOrAdminCancelsButNotOthers() {
        Event event = createPublished();
        publisher.published.clear();
        assertThrows(ForbiddenOperationException.class, () -> cancelEvent.execute(
                new CancelEvent.Command(otherOrganizer, event.id(), "x", false)));

        Event cancelled = cancelEvent.execute(new CancelEvent.Command(organizer, event.id(), "Weather", false));
        assertEquals(EventStatus.CANCELLED, cancelled.status());
        assertEquals(1, publisher.published.size());
        assertEquals("Weather", ((DomainEvent.Cancelled) publisher.published.getFirst()).reason());
    }

    @Test
    void adminCanCancelAnyEvent() {
        Event event = createPublished();
        assertEquals(EventStatus.CANCELLED,
                cancelEvent.execute(new CancelEvent.Command(admin, event.id(), null, false)).status());
    }

    @Test
    void cancelWithSalesIsRefusedAndNothingIsPublished() {
        Event event = createPublished();
        publisher.published.clear();
        assertThrows(EventHasSalesException.class,
                () -> cancelEvent.execute(new CancelEvent.Command(organizer, event.id(), "x", true)));
        assertEquals(EventStatus.PUBLISHED, repository.findById(event.id()).orElseThrow().status());
        assertTrue(publisher.published.isEmpty());
    }

    // ------------------------------------------------------------ queries

    @Test
    void searchReturnsOnlyPublishedAndFilters() {
        createComplete();                                   // draft
        createSubmitted();                                  // submitted
        Event published = createPublished();                // published (Rabat / music)
        List<Event> all = searchEvents.execute(new SearchEvents.Query(null, null, null, null, null, null));
        assertEquals(List.of(published.id()), all.stream().map(Event::id).toList());

        assertEquals(1, searchEvents.execute(new SearchEvents.Query("gnawa", LocalDate.parse("2026-03-01"),
                "MUSIC", "rabat", 0, 10)).size());
        assertTrue(searchEvents.execute(new SearchEvents.Query(null, null, null, "Fes", null, null)).isEmpty());
        assertTrue(searchEvents.execute(new SearchEvents.Query(null, LocalDate.parse("2026-03-02"), null, null,
                null, null)).isEmpty());
    }

    @Test
    void getHidesNonPublishedEventsFromStrangers() {
        Event draft = createComplete();
        assertThrows(EventNotFoundException.class, () -> getEvent.execute(Actor.anonymous(), draft.id()));
        assertThrows(EventNotFoundException.class, () -> getEvent.execute(otherOrganizer, draft.id()));
        assertEquals(draft.id(), getEvent.execute(organizer, draft.id()).id());
        assertEquals(draft.id(), getEvent.execute(admin, draft.id()).id());

        Event published = createPublished();
        assertEquals(published.id(), getEvent.execute(Actor.anonymous(), published.id()).id());
    }
}
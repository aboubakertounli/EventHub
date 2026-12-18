package ma.inpt.eventhub.catalog.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EventTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");
    private static final Instant FUTURE = Instant.parse("2026-03-01T20:00:00Z");

    private static Event completeDraft() {
        return Event.createDraft(UUID.randomUUID(), "org-1", "Gnawa Night", "Live music", "Mohammed V Theatre",
                "Rabat", "music", FUTURE,
                List.of(TicketType.create("Standard", 15_000, 100), TicketType.create("VIP", 40_000, 20)), NOW);
    }

    private static Event minimalDraft() {
        return Event.createDraft(UUID.randomUUID(), "org-1", "Idea", null, null, null, null, null, null, NOW);
    }

    // ------------------------------------------------------------ creation

    @Test
    void createDraftStartsInDraftWithNoDomainEvents() {
        Event event = completeDraft();
        assertEquals(EventStatus.DRAFT, event.status());
        assertEquals(0, event.version());
        assertNull(event.publishedAt());
        assertEquals(120, event.totalCapacity());
        assertTrue(event.pullDomainEvents().isEmpty());
    }

    @Test
    void draftOnlyNeedsATitleAndOrganizer() {
        assertEquals(EventStatus.DRAFT, minimalDraft().status());
        assertThrows(InvalidEventException.class, () -> Event.createDraft(UUID.randomUUID(), "org", " ", null, null,
                null, null, null, null, NOW));
        assertThrows(InvalidEventException.class, () -> Event.createDraft(UUID.randomUUID(), " ", "T", null, null,
                null, null, null, null, NOW));
    }

    @Test
    void ticketTypeInvariants() {
        assertEquals("MAD", TicketType.create("A", 0, 1).currency());
        assertThrows(InvalidEventException.class, () -> TicketType.create("", 100, 1));
        assertThrows(InvalidEventException.class, () -> TicketType.create("A", -1, 1));
        assertThrows(InvalidEventException.class, () -> TicketType.create("A", 100, 0));
        assertThrows(InvalidEventException.class,
                () -> new TicketType(UUID.randomUUID(), "A", 100, "EUR", 5));
    }

    @Test
    void duplicateTicketTypeNamesAreRejected() {
        assertThrows(InvalidEventException.class, () -> Event.createDraft(UUID.randomUUID(), "org", "T", null, null,
                null, null, null, List.of(TicketType.create("Std", 1, 1), TicketType.create("std", 2, 2)), NOW));
    }

    // ------------------------------------------------------------ update

    @Test
    void updateChangesOnlyProvidedFieldsWhileDraft() {
        Event event = completeDraft();
        event.update(new EventUpdate("New title", null, null, "Casablanca", null, null, null));
        assertEquals("New title", event.title());
        assertEquals("Casablanca", event.city());
        assertEquals("Mohammed V Theatre", event.venue());
        assertEquals(2, event.ticketTypes().size());

        event.update(new EventUpdate(null, null, null, null, null, null, List.of(TicketType.create("Only", 1, 5))));
        assertEquals(1, event.ticketTypes().size());
    }

    @Test
    void updateIsRejectedOutsideDraft() {
        Event event = completeDraft();
        event.submit(NOW);
        assertThrows(InvalidEventStateException.class,
                () -> event.update(new EventUpdate("Other", null, null, null, null, null, null)));
    }

    // ------------------------------------------------------------ submit

    @Test
    void submitRequiresPublishableData() {
        InvalidEventException e = assertThrows(InvalidEventException.class, () -> minimalDraft().submit(NOW));
        assertTrue(e.getMessage().contains("venue"));
        assertTrue(e.getMessage().contains("ticket type"));

        Event pastStart = Event.createDraft(UUID.randomUUID(), "org", "T", null, "V", "C", "K",
                NOW.minusSeconds(1), List.of(TicketType.create("A", 1, 1)), NOW);
        assertThrows(InvalidEventException.class, () -> pastStart.submit(NOW));
    }

    @Test
    void submitMovesDraftToSubmittedOnce() {
        Event event = completeDraft();
        event.submit(NOW);
        assertEquals(EventStatus.SUBMITTED, event.status());
        assertThrows(InvalidEventStateException.class, () -> event.submit(NOW));
    }

    // ------------------------------------------------------------ approve

    @Test
    void approvePublishesAndRecordsPublishedDomainEventWithTicketTypes() {
        Event event = completeDraft();
        event.submit(NOW);
        event.approve(NOW);

        assertEquals(EventStatus.PUBLISHED, event.status());
        assertEquals(NOW, event.publishedAt());
        List<DomainEvent> events = event.pullDomainEvents();
        assertEquals(1, events.size());
        DomainEvent.Published published = (DomainEvent.Published) events.getFirst();
        assertEquals(event.id(), published.eventId());
        assertEquals(2, published.ticketTypes().size());
        assertEquals(100, published.ticketTypes().getFirst().capacity());
        assertTrue(event.pullDomainEvents().isEmpty(), "events are drained once pulled");
    }

    @Test
    void approveOnlyFromSubmittedOrSuspended() {
        Event draft = completeDraft();
        assertThrows(InvalidEventStateException.class, () -> draft.approve(NOW));

        Event published = completeDraft();
        published.submit(NOW);
        published.approve(NOW);
        assertThrows(InvalidEventStateException.class, () -> published.approve(NOW));
    }

    @Test
    void approveFailsWhenStartDateHasPassedMeanwhile() {
        Event event = completeDraft();
        event.submit(NOW);
        assertThrows(InvalidEventException.class, () -> event.approve(FUTURE.plusSeconds(1)));
        assertEquals(EventStatus.SUBMITTED, event.status());
    }

    // ------------------------------------------------------------ suspend

    @Test
    void suspendFromPublishedThenReinstateDoesNotRepublish() {
        Event event = completeDraft();
        event.submit(NOW);
        event.approve(NOW);
        event.pullDomainEvents();

        event.suspend();
        assertEquals(EventStatus.SUSPENDED, event.status());
        event.approve(NOW.plusSeconds(60));
        assertEquals(EventStatus.PUBLISHED, event.status());
        assertEquals(NOW, event.publishedAt());
        assertTrue(event.pullDomainEvents().isEmpty(), "downstream already knows this event");
    }

    @Test
    void suspendedNeverPublishedEventPublishesOnFirstApproval() {
        Event event = completeDraft();
        event.submit(NOW);
        event.suspend();
        event.approve(NOW);
        assertEquals(1, event.pullDomainEvents().size());
    }

    @Test
    void suspendRejectedFromDraftAndCancelled() {
        Event draft = completeDraft();
        assertThrows(InvalidEventStateException.class, draft::suspend);
        Event cancelled = completeDraft();
        cancelled.cancel(false, "x", NOW);
        assertThrows(InvalidEventStateException.class, cancelled::suspend);
    }

    // ------------------------------------------------------------ cancel

    @Test
    void cancelPublishedRecordsCancelledDomainEvent() {
        Event event = completeDraft();
        event.submit(NOW);
        event.approve(NOW);
        event.pullDomainEvents();

        event.cancel(false, "Artist unavailable", NOW);

        assertEquals(EventStatus.CANCELLED, event.status());
        DomainEvent.Cancelled cancelled = (DomainEvent.Cancelled) event.pullDomainEvents().getFirst();
        assertEquals("Artist unavailable", cancelled.reason());
        assertEquals(event.id(), cancelled.eventId());
    }

    @Test
    void cancelNeverPublishedEventIsSilent() {
        Event event = completeDraft();
        event.cancel(false, null, NOW);
        assertEquals(EventStatus.CANCELLED, event.status());
        assertTrue(event.pullDomainEvents().isEmpty());
    }

    @Test
    void cancelIsRefusedWhenThereAreSales() {
        Event event = completeDraft();
        event.submit(NOW);
        event.approve(NOW);
        event.pullDomainEvents();

        assertThrows(EventHasSalesException.class, () -> event.cancel(true, "x", NOW));
        assertEquals(EventStatus.PUBLISHED, event.status());
        assertTrue(event.pullDomainEvents().isEmpty());
    }

    @Test
    void cancelTwiceIsRejected() {
        Event event = completeDraft();
        event.cancel(false, "x", NOW);
        assertThrows(InvalidEventStateException.class, () -> event.cancel(false, "x", NOW));
    }

    // ------------------------------------------------------------ remove

    @Test
    void removableOnlyWhenSubmittedOrSuspendedAndNeverPublished() {
        Event draft = completeDraft();
        assertFalse(draft.isRemovable());

        Event submitted = completeDraft();
        submitted.submit(NOW);
        assertTrue(submitted.isRemovable());

        Event suspendedNeverPublished = completeDraft();
        suspendedNeverPublished.submit(NOW);
        suspendedNeverPublished.suspend();
        assertTrue(suspendedNeverPublished.isRemovable());

        Event suspendedAfterPublication = completeDraft();
        suspendedAfterPublication.submit(NOW);
        suspendedAfterPublication.approve(NOW);
        suspendedAfterPublication.suspend();
        assertFalse(suspendedAfterPublication.isRemovable());
        assertThrows(InvalidEventStateException.class, suspendedAfterPublication::ensureRemovable);

        Event published = completeDraft();
        published.submit(NOW);
        published.approve(NOW);
        assertFalse(published.isRemovable());
    }

    // ------------------------------------------------------------ persistence helpers

    @Test
    void rehydrateAndWithVersionKeepState() {
        Event event = completeDraft();
        event.submit(NOW);
        Event copy = event.withVersion(7);
        assertEquals(7, copy.version());
        assertEquals(event.status(), copy.status());
        assertEquals(event.ticketTypes(), copy.ticketTypes());
        assertNotNull(copy.createdAt());
        assertTrue(copy.isOwnedBy("org-1"));
        assertFalse(copy.isOwnedBy("someone-else"));
    }
}
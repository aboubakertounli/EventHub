package ma.inpt.eventhub.notification.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import ma.inpt.eventhub.notification.application.InMemoryPorts.DirectUnitOfWork;
import ma.inpt.eventhub.notification.application.InMemoryPorts.Holders;
import ma.inpt.eventhub.notification.application.InMemoryPorts.Notifications;
import ma.inpt.eventhub.notification.application.InMemoryPorts.Processed;
import ma.inpt.eventhub.notification.application.port.in.IngestNotificationEventsUseCase.EventCancelledCommand;
import ma.inpt.eventhub.notification.application.port.in.IngestNotificationEventsUseCase.ReminderDueCommand;
import ma.inpt.eventhub.notification.application.port.in.IngestNotificationEventsUseCase.TicketsIssuedCommand;
import ma.inpt.eventhub.notification.domain.Notification;
import ma.inpt.eventhub.notification.domain.NotificationKind;
import ma.inpt.eventhub.notification.domain.NotificationStatus;

class NotificationIngestServiceTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

    private final Notifications notifications = new Notifications();
    private final Holders holders = new Holders();
    private final Processed processed = new Processed();
    private NotificationIngestService service;

    @BeforeEach
    void setUp() {
        service = new NotificationIngestService(notifications, holders, processed, new DirectUnitOfWork(),
                Clock.fixed(NOW, ZoneOffset.UTC));
    }

    private static TicketsIssuedCommand issued(UUID eventId, String order, String customer, String email) {
        return new TicketsIssuedCommand(eventId, order, "cat-1", customer, email, 2,
                List.of("tickets/a.png", "tickets/b.png"));
    }

    @Test
    void ticketsIssuedQueuesAPendingConfirmationAndRemembersTheHolder() {
        service.handle(issued(UUID.randomUUID(), "o1", "alice", null));

        assertThat(notifications.byId.values()).singleElement().satisfies(n -> {
            assertThat(n.kind()).isEqualTo(NotificationKind.TICKETS_ISSUED);
            assertThat(n.template()).isEqualTo("tickets-issued");
            assertThat(n.recipient()).isEqualTo("alice");
            assertThat(n.status()).isEqualTo(NotificationStatus.PENDING);
            assertThat(n.payload()).containsEntry("orderId", "o1").containsEntry("ticketCount", 2);
        });
        assertThat(holders.findByCatalogEvent("cat-1")).hasSize(1);
    }

    @Test
    void emailIsPreferredAsRecipient() {
        service.handle(issued(UUID.randomUUID(), "o1", "alice", "alice@example.org"));
        assertThat(notifications.byId.values()).singleElement()
                .satisfies(n -> assertThat(n.recipient()).isEqualTo("alice@example.org"));
    }

    @Test
    void redeliveredMessagesAreIgnored() {
        UUID id = UUID.randomUUID();
        service.handle(issued(id, "o1", "alice", null));
        service.handle(issued(id, "o1", "alice", null));
        assertThat(notifications.byId).hasSize(1);
    }

    @Test
    void reminderQueuesAReminder() {
        service.handle(new ReminderDueCommand(UUID.randomUUID(), "o1", "cat-1", "alice", null, NOW.plusSeconds(86400),
                NOW));
        assertThat(notifications.byId.values()).singleElement().satisfies(n -> {
            assertThat(n.kind()).isEqualTo(NotificationKind.EVENT_REMINDER);
            assertThat(n.payload()).containsKey("startsAt");
        });
    }

    @Test
    void eventCancellationIsFannedOutToEveryTicketHolderOfThatEventOnly() {
        service.handle(issued(UUID.randomUUID(), "o1", "alice", null));
        service.handle(issued(UUID.randomUUID(), "o2", "bob", null));
        service.handle(new TicketsIssuedCommand(UUID.randomUUID(), "o3", "other-event", "carol", null, 1, List.of()));
        notifications.byId.clear();

        service.handle(new EventCancelledCommand(UUID.randomUUID(), "cat-1", "Concert", "Venue closed", NOW));

        assertThat(notifications.byId.values()).extracting(Notification::recipient)
                .containsExactlyInAnyOrder("alice", "bob");
        assertThat(notifications.byId.values()).allSatisfy(n -> {
            assertThat(n.kind()).isEqualTo(NotificationKind.EVENT_CANCELLED);
            assertThat(n.payload()).containsEntry("reason", "Venue closed").containsEntry("title", "Concert");
        });
    }

    @Test
    void eventCancellationWithoutHoldersCreatesNothing() {
        service.handle(new EventCancelledCommand(UUID.randomUUID(), "cat-9", null, "x", NOW));
        assertThat(notifications.byId).isEmpty();
    }

    @Test
    void missingRecipientIsRejected() {
        assertThatThrownBy(() -> service.handle(issued(UUID.randomUUID(), "o1", " ", null)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
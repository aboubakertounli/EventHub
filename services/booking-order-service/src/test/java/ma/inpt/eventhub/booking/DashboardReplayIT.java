package ma.inpt.eventhub.booking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import ma.inpt.eventhub.booking.application.HoldResult;
import ma.inpt.eventhub.booking.application.HoldSeatsCommand;
import ma.inpt.eventhub.booking.application.OpenInventoryCommand;
import ma.inpt.eventhub.booking.application.OrganizerStats;
import ma.inpt.eventhub.booking.support.TestWiring;

@Testcontainers(disabledWithoutDocker = true)
class DashboardReplayIT {

    @Container
    @SuppressWarnings("resource")
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("booking_db")
            .withUsername("eventhub")
            .withPassword("eventhub");

    private static TestWiring wiring;

    @BeforeAll
    static void setUp() {
        wiring = TestWiring.create(POSTGRES);
    }

    @AfterAll
    static void tearDown() {
        if (wiring != null) {
            wiring.close();
        }
    }

    @Test
    void wipeAndReplayYieldsSameDashboardTotals() {
        String eventId = "evt-replay";
        String ticketTypeId = "tt-replay";

        wiring.tx.executeWithoutResult(status -> wiring.service.openInventory(new OpenInventoryCommand(
                eventId, "org-1", Instant.now().plusSeconds(86_400),
                List.of(new OpenInventoryCommand.TicketType(ticketTypeId, 10, 15_000, "MAD")))));

        HoldResult hold = wiring.tx.execute(status -> wiring.service.hold(
                new HoldSeatsCommand("att-1", eventId, ticketTypeId, 2)));
        assertTrue(hold.accepted());

        wiring.tx.executeWithoutResult(status -> wiring.service.requestPayment(hold.orderId()));
        wiring.tx.executeWithoutResult(status -> wiring.service.applyPaymentCompleted(
                UUID.randomUUID(), hold.orderId(), "pay-ref-1", 30_000, "MAD"));

        wiring.tx.executeWithoutResult(status -> wiring.service.catchUpDashboard());
        OrganizerStats before = wiring.service.getOrganizerStats(eventId);
        assertEquals(10, before.totalCapacity());
        assertEquals(0, before.totalHeld());
        assertEquals(2, before.totalSold());
        assertEquals(30_000, before.totalRevenueCents());

        int projected = wiring.tx.execute(status -> wiring.service.replayDashboard());
        assertTrue(projected > 0);

        OrganizerStats after = wiring.service.getOrganizerStats(eventId);
        assertEquals(before.totalCapacity(), after.totalCapacity());
        assertEquals(before.totalHeld(), after.totalHeld());
        assertEquals(before.totalSold(), after.totalSold());
        assertEquals(before.totalRevenueCents(), after.totalRevenueCents());
    }
}
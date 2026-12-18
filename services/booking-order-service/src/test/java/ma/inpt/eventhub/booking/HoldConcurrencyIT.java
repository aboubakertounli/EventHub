package ma.inpt.eventhub.booking;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import ma.inpt.eventhub.booking.application.HoldResult;
import ma.inpt.eventhub.booking.application.HoldSeatsCommand;
import ma.inpt.eventhub.booking.application.OpenInventoryCommand;
import ma.inpt.eventhub.booking.support.TestWiring;

@Testcontainers(disabledWithoutDocker = true)
class HoldConcurrencyIT {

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
        wiring.tx.executeWithoutResult(status -> wiring.service.openInventory(new OpenInventoryCommand(
                "evt-concurrency",
                "org-1",
                Instant.now().plusSeconds(86_400),
                List.of(new OpenInventoryCommand.TicketType("tt-one-seat", 1, 10_000, "MAD")))));
    }

    @AfterAll
    static void tearDown() {
        if (wiring != null) {
            wiring.close();
        }
    }

    @Test
    void fiftyConcurrentHoldsAgainstOneSeatAcceptExactlyOne() throws Exception {
        int threads = 50;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger accepted = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();

        for (int i = 0; i < threads; i++) {
            final int idx = i;
            pool.submit(() -> {
                ready.countDown();
                try {
                    start.await(30, TimeUnit.SECONDS);
                    HoldResult result = wiring.tx.execute(status -> wiring.service.hold(
                            new HoldSeatsCommand("att-" + idx, "evt-concurrency", "tt-one-seat", 1)));
                    if (result != null && result.accepted()) {
                        accepted.incrementAndGet();
                    } else {
                        rejected.incrementAndGet();
                    }
                } catch (Exception e) {
                    rejected.incrementAndGet();
                }
            });
        }

        assertTrue(ready.await(30, TimeUnit.SECONDS));
        start.countDown();
        pool.shutdown();
        assertTrue(pool.awaitTermination(60, TimeUnit.SECONDS));

        assertEquals(1, accepted.get(), "exactly one hold must succeed");
        assertEquals(threads - 1, rejected.get());

        Integer held = wiring.jdbc.queryForObject(
                "SELECT held FROM stock_lines WHERE ticket_type_id = ?", Integer.class, "tt-one-seat");
        assertEquals(1, held);
    }
}
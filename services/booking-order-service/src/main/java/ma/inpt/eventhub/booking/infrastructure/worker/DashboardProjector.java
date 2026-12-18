package ma.inpt.eventhub.booking.infrastructure.worker;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import ma.inpt.eventhub.booking.application.BookingApplicationService;

/**
 * Asynchronous CQRS projector: polls the event journal and folds new events into the
 * organizer dashboard read model (runs after the write side has committed).
 */
@Component
public class DashboardProjector {

    private static final Logger log = LoggerFactory.getLogger(DashboardProjector.class);

    private final BookingApplicationService booking;

    public DashboardProjector(BookingApplicationService booking) {
        this.booking = booking;
    }

    @Scheduled(fixedDelayString = "${booking.projection.poll-delay-ms:2000}")
    public void project() {
        try {
            booking.catchUpDashboard();
        } catch (Exception e) {
            log.warn("Dashboard projection failed", e);
        }
    }
}

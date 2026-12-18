package ma.inpt.eventhub.booking.infrastructure.worker;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import ma.inpt.eventhub.booking.application.BookingApplicationService;

/** Periodically expires stale holds (leased via FOR UPDATE SKIP LOCKED inside the use case). */
@Component
public class ExpireHoldsJob {

    private static final Logger log = LoggerFactory.getLogger(ExpireHoldsJob.class);

    private final BookingApplicationService booking;

    public ExpireHoldsJob(BookingApplicationService booking) {
        this.booking = booking;
    }

    @Scheduled(fixedDelayString = "${booking.expiry.poll-delay-ms:5000}")
    public void sweep() {
        try {
            int expired = booking.expireHolds();
            if (expired > 0) {
                log.info("Expired {} stale hold(s)", expired);
            }
        } catch (Exception e) {
            log.warn("Expiry sweep failed", e);
        }
    }
}

package ma.inpt.eventhub.booking.application.port;

import java.time.Instant;

/** Abstraction over the wall clock (so time can be controlled in tests). */
public interface ClockPort {

    Instant now();
}

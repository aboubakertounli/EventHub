package ma.inpt.eventhub.catalog.application.port;

import java.time.Instant;

public interface ClockPort {

    Instant now();
}
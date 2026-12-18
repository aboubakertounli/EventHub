package ma.inpt.eventhub.booking.infrastructure.system;

import java.time.Instant;

import org.springframework.stereotype.Component;

import ma.inpt.eventhub.booking.application.port.ClockPort;

@Component
public class SystemClock implements ClockPort {

    @Override
    public Instant now() {
        return Instant.now();
    }
}

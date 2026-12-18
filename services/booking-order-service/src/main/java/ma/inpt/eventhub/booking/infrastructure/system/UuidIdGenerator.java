package ma.inpt.eventhub.booking.infrastructure.system;

import java.util.UUID;

import org.springframework.stereotype.Component;

import ma.inpt.eventhub.booking.application.port.IdGenerator;

@Component
public class UuidIdGenerator implements IdGenerator {

    @Override
    public UUID newEventId() {
        return UUID.randomUUID();
    }

    @Override
    public String newOrderId() {
        return UUID.randomUUID().toString();
    }
}

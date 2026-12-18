package ma.inpt.eventhub.qr.messaging;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.ObjectMapper;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import ma.inpt.eventhub.contracts.MessageTypes;
import ma.inpt.eventhub.qr.qr.GenerateTicketQrCodes;
import ma.inpt.eventhub.qr.qr.TicketRef;

/** Trigger of the function: one {@code TicketsIssued} message in, one QR image per ticket out. */
@Component
public class TicketsIssuedListener {

    private static final Logger log = LoggerFactory.getLogger(TicketsIssuedListener.class);

    private final ObjectMapper objectMapper;
    private final GenerateTicketQrCodes function;
    private final Counter generated;

    public TicketsIssuedListener(ObjectMapper objectMapper, GenerateTicketQrCodes function,
                                 MeterRegistry meterRegistry) {
        this.objectMapper = objectMapper;
        this.function = function;
        this.generated = Counter.builder("ticket.qr.generated").description("QR images stored")
                .register(meterRegistry);
    }

    @RabbitListener(queues = "${eventhub.messaging.queue:ticket-qr-function.tickets-issued}")
    public void onMessage(Message message) {
        IncomingMessage incoming = IncomingMessage.parse(message, objectMapper);
        if (!MessageTypes.TICKETS_ISSUED.equals(incoming.type())) {
            throw new MalformedMessageException("Unsupported messageType " + incoming.type());
        }
        List<TicketRef> tickets;
        try {
            tickets = TicketRef.fromMessage(incoming.body());
        } catch (IllegalArgumentException e) {
            throw new MalformedMessageException("Invalid TicketsIssued: " + e.getMessage(), e);
        }
        int stored = function.apply(tickets);
        generated.increment(stored);
        log.info("TicketsIssued {}: {} QR code(s) stored", incoming.eventId(), stored);
    }
}
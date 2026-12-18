package ma.inpt.eventhub.booking.infrastructure.persistence;

import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import ma.inpt.eventhub.booking.domain.event.DomainEvent;
import ma.inpt.eventhub.booking.domain.event.InventoryOpened;
import ma.inpt.eventhub.booking.domain.event.LatePaymentReceived;
import ma.inpt.eventhub.booking.domain.event.OrderExpired;
import ma.inpt.eventhub.booking.domain.event.PaymentDeclined;
import ma.inpt.eventhub.booking.domain.event.PaymentRecorded;
import ma.inpt.eventhub.booking.domain.event.PaymentRequested;
import ma.inpt.eventhub.booking.domain.event.RefundRecorded;
import ma.inpt.eventhub.booking.domain.event.RefundRequested;
import ma.inpt.eventhub.booking.domain.event.SeatsHeld;
import ma.inpt.eventhub.booking.domain.event.SeatsReleased;
import ma.inpt.eventhub.booking.domain.event.TicketCheckedIn;
import ma.inpt.eventhub.booking.domain.event.TicketsIssued;

/**
 * Serializes domain events to/from the JSONB {@code payload} column of the journal. The persisted {@code type}
 * column is the event's simple class name and drives deserialization.
 */
@Component
public class EventSerializer {

    private final ObjectMapper objectMapper;

    public EventSerializer(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public String typeOf(DomainEvent event) {
        return event.getClass().getSimpleName();
    }

    public String toJson(DomainEvent event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialize event " + typeOf(event), e);
        }
    }

    public DomainEvent fromJson(String type, String json) {
        Class<? extends DomainEvent> target = switch (type) {
            case "SeatsHeld" -> SeatsHeld.class;
            case "PaymentRequested" -> PaymentRequested.class;
            case "PaymentRecorded" -> PaymentRecorded.class;
            case "PaymentDeclined" -> PaymentDeclined.class;
            case "TicketsIssued" -> TicketsIssued.class;
            case "TicketCheckedIn" -> TicketCheckedIn.class;
            case "OrderExpired" -> OrderExpired.class;
            case "RefundRequested" -> RefundRequested.class;
            case "RefundRecorded" -> RefundRecorded.class;
            case "LatePaymentReceived" -> LatePaymentReceived.class;
            case "InventoryOpened" -> InventoryOpened.class;
            case "SeatsReleased" -> SeatsReleased.class;
            default -> throw new IllegalArgumentException("Unknown event type: " + type);
        };
        try {
            return objectMapper.readValue(json, target);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot deserialize event " + type, e);
        }
    }
}

package ma.inpt.eventhub.catalog.infrastructure.web.dto;

import ma.inpt.eventhub.catalog.application.usecase.DecideEvent;

import java.util.UUID;

/** {@code status} and {@code event} are null when the event was removed. */
public record DecisionResponse(UUID eventId, DecideEvent.Outcome outcome, String status, EventResponse event) {

    public static DecisionResponse from(DecideEvent.Result result) {
        return new DecisionResponse(result.eventId(), result.outcome(),
                result.event() == null ? null : result.event().status().name(),
                result.event() == null ? null : EventResponse.from(result.event()));
    }
}
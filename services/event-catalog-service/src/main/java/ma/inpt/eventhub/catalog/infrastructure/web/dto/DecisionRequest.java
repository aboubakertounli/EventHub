package ma.inpt.eventhub.catalog.infrastructure.web.dto;

import jakarta.validation.constraints.NotNull;
import ma.inpt.eventhub.catalog.application.usecase.DecideEvent;

public record DecisionRequest(@NotNull DecideEvent.Decision decision) {
}
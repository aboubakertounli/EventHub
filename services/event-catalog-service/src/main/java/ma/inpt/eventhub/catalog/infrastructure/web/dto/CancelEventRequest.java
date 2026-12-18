package ma.inpt.eventhub.catalog.infrastructure.web.dto;

import jakarta.validation.constraints.Size;

public record CancelEventRequest(@Size(max = 500) String reason) {
}
package ma.inpt.eventhub.catalog.infrastructure.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import ma.inpt.eventhub.catalog.application.TicketTypeDraft;

import java.time.Instant;
import java.util.List;

public record CreateEventRequest(
        @NotBlank @Size(max = 200) String title,
        @Size(max = 10_000) String description,
        @Size(max = 200) String venue,
        @Size(max = 100) String city,
        @Size(max = 100) String category,
        Instant startsAt,
        @Valid List<TicketTypeRequest> ticketTypes) {

    public List<TicketTypeDraft> ticketTypeDrafts() {
        return ticketTypes == null ? List.of() : ticketTypes.stream().map(TicketTypeRequest::toDraft).toList();
    }
}
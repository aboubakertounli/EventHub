package ma.inpt.eventhub.catalog.infrastructure.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import ma.inpt.eventhub.catalog.application.TicketTypeDraft;

public record TicketTypeRequest(
        @NotBlank @Size(max = 100) String name,
        @NotNull @PositiveOrZero Long priceCents,
        @Pattern(regexp = "MAD", message = "only MAD is supported") String currency,
        @NotNull @Positive Integer capacity) {

    public TicketTypeDraft toDraft() {
        return new TicketTypeDraft(name, priceCents, capacity);
    }
}
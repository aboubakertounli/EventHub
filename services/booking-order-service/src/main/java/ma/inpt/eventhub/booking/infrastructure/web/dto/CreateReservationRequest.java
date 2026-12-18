package ma.inpt.eventhub.booking.infrastructure.web.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

/** POST /api/reservations body. */
public record CreateReservationRequest(
        @NotBlank String eventId,
        @NotBlank String ticketTypeId,
        @Min(1) int quantity) {
}

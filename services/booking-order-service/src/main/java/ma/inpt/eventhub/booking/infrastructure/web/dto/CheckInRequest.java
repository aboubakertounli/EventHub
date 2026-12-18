package ma.inpt.eventhub.booking.infrastructure.web.dto;

import jakarta.validation.constraints.NotBlank;

/** POST /api/checkin body. */
public record CheckInRequest(
        @NotBlank String code,
        String gate) {
}

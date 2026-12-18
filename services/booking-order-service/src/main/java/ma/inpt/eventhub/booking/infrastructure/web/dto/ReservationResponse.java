package ma.inpt.eventhub.booking.infrastructure.web.dto;

/** Response for hold / pay / cancel actions. */
public record ReservationResponse(String orderId, String status, String message) {
}

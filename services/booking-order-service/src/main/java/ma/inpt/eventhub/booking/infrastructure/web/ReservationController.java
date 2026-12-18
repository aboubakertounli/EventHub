package ma.inpt.eventhub.booking.infrastructure.web;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import ma.inpt.eventhub.booking.application.BookingApplicationService;
import ma.inpt.eventhub.booking.application.HoldResult;
import ma.inpt.eventhub.booking.application.HoldSeatsCommand;
import ma.inpt.eventhub.booking.application.OrderView;
import ma.inpt.eventhub.booking.infrastructure.web.dto.CreateReservationRequest;
import ma.inpt.eventhub.booking.infrastructure.web.dto.ReservationResponse;

@RestController
@RequestMapping("/api/reservations")
public class ReservationController {

    private final BookingApplicationService booking;

    public ReservationController(BookingApplicationService booking) {
        this.booking = booking;
    }

    @PostMapping
    public ResponseEntity<ReservationResponse> create(@Valid @RequestBody CreateReservationRequest req,
                                                      Authentication auth) {
        HoldResult result = booking.hold(new HoldSeatsCommand(subject(auth), req.eventId(),
                req.ticketTypeId(), req.quantity()));
        if (!result.accepted()) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(new ReservationResponse(null, "REJECTED", result.rejectionReason()));
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new ReservationResponse(result.orderId(), "HELD", null));
    }

    @PostMapping("/{id}/pay")
    public ResponseEntity<ReservationResponse> pay(@PathVariable("id") String orderId) {
        booking.requestPayment(orderId);
        return ResponseEntity.accepted()
                .body(new ReservationResponse(orderId, "PAYMENT_PENDING", null));
    }

    @PostMapping("/{id}/cancel")
    public ResponseEntity<ReservationResponse> cancel(@PathVariable("id") String orderId,
                                                      Authentication auth) {
        HoldResult result = booking.cancelOrder(orderId, subject(auth));
        if (!result.accepted()) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(new ReservationResponse(orderId, "REJECTED", result.rejectionReason()));
        }
        return ResponseEntity.ok(new ReservationResponse(orderId, "REFUND_PENDING", null));
    }

    @GetMapping
    public List<OrderView> mine(Authentication auth) {
        return booking.listOrdersForAttendee(subject(auth));
    }

    @GetMapping("/{id}")
    public ResponseEntity<OrderView> get(@PathVariable("id") String orderId, Authentication auth) {
        return booking.getOrder(orderId, subject(auth))
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private static String subject(Authentication auth) {
        return auth != null ? auth.getName() : "anonymous";
    }
}
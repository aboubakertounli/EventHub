package ma.inpt.eventhub.booking.infrastructure.web;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ma.inpt.eventhub.booking.application.BookingApplicationService;
import ma.inpt.eventhub.booking.application.CheckInResult;
import ma.inpt.eventhub.booking.infrastructure.web.dto.CheckInRequest;

@RestController
@RequestMapping("/api/checkin")
public class CheckInController {

    private final BookingApplicationService booking;

    public CheckInController(BookingApplicationService booking) {
        this.booking = booking;
    }

    @PostMapping
    public ResponseEntity<CheckInResult> checkIn(@Valid @RequestBody CheckInRequest request) {
        String gate = request.gate() == null || request.gate().isBlank() ? "gate" : request.gate();
        CheckInResult result = booking.checkIn(request.code(), gate);
        if (!result.accepted()) {
            return ResponseEntity.badRequest().body(result);
        }
        return ResponseEntity.ok(result);
    }
}

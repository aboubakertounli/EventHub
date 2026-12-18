package ma.inpt.eventhub.booking.infrastructure.web;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ma.inpt.eventhub.booking.application.BookingApplicationService;

@RestController
@RequestMapping("/api/internal")
public class InternalController {

    private final BookingApplicationService booking;

    public InternalController(BookingApplicationService booking) {
        this.booking = booking;
    }

    @PostMapping("/replay-dashboard")
    public ResponseEntity<Map<String, Object>> replayDashboard() {
        int projected = booking.replayDashboard();
        return ResponseEntity.ok(Map.of("projected", projected));
    }
}

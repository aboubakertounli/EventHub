package ma.inpt.eventhub.booking.infrastructure.web;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ma.inpt.eventhub.booking.application.BookingApplicationService;
import ma.inpt.eventhub.booking.application.OrganizerStats;

@RestController
@RequestMapping("/api/organizer")
public class OrganizerController {

    private final BookingApplicationService booking;

    public OrganizerController(BookingApplicationService booking) {
        this.booking = booking;
    }

    @GetMapping("/events/{eventId}/stats")
    public ResponseEntity<OrganizerStats> stats(@PathVariable("eventId") String eventId) {
        return ResponseEntity.ok(booking.getOrganizerStats(eventId));
    }
}

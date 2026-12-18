package ma.inpt.eventhub.booking.infrastructure.web;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import ma.inpt.eventhub.booking.application.BookingApplicationService;

@RestController
@RequestMapping("/api/tickets")
public class TicketController {

    private final BookingApplicationService booking;

    public TicketController(BookingApplicationService booking) {
        this.booking = booking;
    }

    @GetMapping("/{code}/qr")
    public ResponseEntity<byte[]> downloadQr(@PathVariable("code") String ticketCode) {
        return booking.downloadQr(ticketCode)
                .map(bytes -> ResponseEntity.ok()
                        .header(HttpHeaders.CONTENT_DISPOSITION,
                                "inline; filename=\"" + ticketCode + ".png\"")
                        .contentType(MediaType.IMAGE_PNG)
                        .body(bytes))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}

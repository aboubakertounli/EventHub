package ma.inpt.eventhub.catalog.infrastructure.web;

import jakarta.validation.Valid;
import ma.inpt.eventhub.catalog.application.Actor;
import ma.inpt.eventhub.catalog.application.usecase.CancelEvent;
import ma.inpt.eventhub.catalog.application.usecase.CreateEvent;
import ma.inpt.eventhub.catalog.application.usecase.GetEvent;
import ma.inpt.eventhub.catalog.application.usecase.ListOrganizerEvents;
import ma.inpt.eventhub.catalog.application.usecase.SearchEvents;
import ma.inpt.eventhub.catalog.application.usecase.SubmitEvent;
import ma.inpt.eventhub.catalog.application.usecase.UpdateEvent;
import ma.inpt.eventhub.catalog.domain.Event;
import ma.inpt.eventhub.catalog.infrastructure.web.dto.CancelEventRequest;
import ma.inpt.eventhub.catalog.infrastructure.web.dto.CreateEventRequest;
import ma.inpt.eventhub.catalog.infrastructure.web.dto.EventResponse;
import ma.inpt.eventhub.catalog.infrastructure.web.dto.UpdateEventRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/events")
public class EventController {

    private final CreateEvent createEvent;
    private final UpdateEvent updateEvent;
    private final SubmitEvent submitEvent;
    private final CancelEvent cancelEvent;
    private final SearchEvents searchEvents;
    private final GetEvent getEvent;
    private final ListOrganizerEvents listOrganizerEvents;

    public EventController(CreateEvent createEvent, UpdateEvent updateEvent, SubmitEvent submitEvent,
                           CancelEvent cancelEvent, SearchEvents searchEvents, GetEvent getEvent,
                           ListOrganizerEvents listOrganizerEvents) {
        this.createEvent = createEvent;
        this.updateEvent = updateEvent;
        this.submitEvent = submitEvent;
        this.cancelEvent = cancelEvent;
        this.searchEvents = searchEvents;
        this.getEvent = getEvent;
        this.listOrganizerEvents = listOrganizerEvents;
    }

    @PostMapping
    public ResponseEntity<EventResponse> create(@Valid @RequestBody CreateEventRequest request,
                                                Authentication authentication) {
        Actor actor = ActorResolver.from(authentication);
        Event event = createEvent.execute(new CreateEvent.Command(actor, request.title(), request.description(),
                request.venue(), request.city(), request.category(), request.startsAt(),
                request.ticketTypeDrafts()));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(event.id())
                .toUri();
        return ResponseEntity.created(location).body(EventResponse.from(event));
    }

    @PatchMapping("/{id}")
    public EventResponse update(@PathVariable("id") UUID id, @Valid @RequestBody UpdateEventRequest request,
                                Authentication authentication) {
        Actor actor = ActorResolver.from(authentication);
        return EventResponse.from(updateEvent.execute(new UpdateEvent.Command(actor, id, request.title(),
                request.description(), request.venue(), request.city(), request.category(), request.startsAt(),
                request.ticketTypeDrafts())));
    }

    @PostMapping("/{id}/submit")
    public EventResponse submit(@PathVariable("id") UUID id, Authentication authentication) {
        return EventResponse.from(submitEvent.execute(ActorResolver.from(authentication), id));
    }

    @PostMapping("/{id}/cancel")
    public EventResponse cancel(@PathVariable("id") UUID id,
                                @Valid @RequestBody(required = false) CancelEventRequest request,
                                Authentication authentication) {
        Actor actor = ActorResolver.from(authentication);
        // The catalog has no view of bookings yet, so it cannot know about sales: hasSales is always false here.
        return EventResponse.from(cancelEvent.execute(new CancelEvent.Command(actor, id,
                request == null ? null : request.reason(), false)));
    }

    @GetMapping("/mine")
    public List<EventResponse> mine(Authentication authentication) {
        return listOrganizerEvents.execute(ActorResolver.from(authentication)).stream()
                .map(EventResponse::from).toList();
    }

    @GetMapping
    public List<EventResponse> search(@RequestParam(name = "keyword", required = false) String keyword,
                                      @RequestParam(name = "date", required = false)
                                      @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                      @RequestParam(name = "category", required = false) String category,
                                      @RequestParam(name = "city", required = false) String city,
                                      @RequestParam(name = "page", required = false) Integer page,
                                      @RequestParam(name = "size", required = false) Integer size) {
        return searchEvents.execute(new SearchEvents.Query(keyword, date, category, city, page, size)).stream()
                .map(EventResponse::from).toList();
    }

    @GetMapping("/{id}")
    public EventResponse get(@PathVariable("id") UUID id, Authentication authentication) {
        return EventResponse.from(getEvent.execute(ActorResolver.from(authentication), id));
    }
}
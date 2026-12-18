package ma.inpt.eventhub.catalog.infrastructure.web;

import jakarta.validation.Valid;
import ma.inpt.eventhub.catalog.application.usecase.DecideEvent;
import ma.inpt.eventhub.catalog.application.usecase.ListEventsForAdmin;
import ma.inpt.eventhub.catalog.domain.EventStatus;
import ma.inpt.eventhub.catalog.infrastructure.web.dto.DecisionRequest;
import ma.inpt.eventhub.catalog.infrastructure.web.dto.DecisionResponse;
import ma.inpt.eventhub.catalog.infrastructure.web.dto.EventResponse;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin/events")
public class AdminEventController {

    private final DecideEvent decideEvent;
    private final ListEventsForAdmin listEventsForAdmin;

    public AdminEventController(DecideEvent decideEvent, ListEventsForAdmin listEventsForAdmin) {
        this.decideEvent = decideEvent;
        this.listEventsForAdmin = listEventsForAdmin;
    }

    @GetMapping
    public List<EventResponse> list(@RequestParam(name = "status", required = false) EventStatus status,
                                    Authentication authentication) {
        return listEventsForAdmin.execute(ActorResolver.from(authentication), status).stream()
                .map(EventResponse::from).toList();
    }

    @PostMapping("/{id}/decision")
    public DecisionResponse decide(@PathVariable("id") UUID id, @Valid @RequestBody DecisionRequest request,
                                   Authentication authentication) {
        return DecisionResponse.from(decideEvent.execute(
                new DecideEvent.Command(ActorResolver.from(authentication), id, request.decision())));
    }
}
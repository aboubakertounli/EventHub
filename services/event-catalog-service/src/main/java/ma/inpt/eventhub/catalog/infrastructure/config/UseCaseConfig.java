package ma.inpt.eventhub.catalog.infrastructure.config;

import ma.inpt.eventhub.catalog.application.port.ClockPort;
import ma.inpt.eventhub.catalog.application.port.EventPublisher;
import ma.inpt.eventhub.catalog.application.port.EventRepository;
import ma.inpt.eventhub.catalog.application.port.TransactionPort;
import ma.inpt.eventhub.catalog.application.usecase.CancelEvent;
import ma.inpt.eventhub.catalog.application.usecase.CreateEvent;
import ma.inpt.eventhub.catalog.application.usecase.DecideEvent;
import ma.inpt.eventhub.catalog.application.usecase.GetEvent;
import ma.inpt.eventhub.catalog.application.usecase.ListEventsForAdmin;
import ma.inpt.eventhub.catalog.application.usecase.ListOrganizerEvents;
import ma.inpt.eventhub.catalog.application.usecase.SearchEvents;
import ma.inpt.eventhub.catalog.application.usecase.SubmitEvent;
import ma.inpt.eventhub.catalog.application.usecase.UpdateEvent;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.time.Instant;

/** Wires the framework-free application layer: use cases are plain objects built from ports. */
@Configuration(proxyBeanMethods = false)
public class UseCaseConfig {

    @Bean
    ClockPort clockPort() {
        Clock clock = Clock.systemUTC();
        return () -> Instant.now(clock);
    }

    @Bean
    CreateEvent createEvent(EventRepository repository, ClockPort clock, TransactionPort tx) {
        return new CreateEvent(repository, clock, tx);
    }

    @Bean
    UpdateEvent updateEvent(EventRepository repository, TransactionPort tx) {
        return new UpdateEvent(repository, tx);
    }

    @Bean
    SubmitEvent submitEvent(EventRepository repository, ClockPort clock, TransactionPort tx) {
        return new SubmitEvent(repository, clock, tx);
    }

    @Bean
    CancelEvent cancelEvent(EventRepository repository, EventPublisher publisher, ClockPort clock,
                            TransactionPort tx) {
        return new CancelEvent(repository, publisher, clock, tx);
    }

    @Bean
    DecideEvent decideEvent(EventRepository repository, EventPublisher publisher, ClockPort clock,
                            TransactionPort tx, CancelEvent cancelEvent) {
        return new DecideEvent(repository, publisher, clock, tx, cancelEvent);
    }

    @Bean
    SearchEvents searchEvents(EventRepository repository) {
        return new SearchEvents(repository);
    }

    @Bean
    GetEvent getEvent(EventRepository repository) {
        return new GetEvent(repository);
    }

    @Bean
    ListOrganizerEvents listOrganizerEvents(EventRepository repository) {
        return new ListOrganizerEvents(repository);
    }

    @Bean
    ListEventsForAdmin listEventsForAdmin(EventRepository repository) {
        return new ListEventsForAdmin(repository);
    }
}
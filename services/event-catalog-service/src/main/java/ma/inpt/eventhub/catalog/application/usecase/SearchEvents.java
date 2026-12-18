package ma.inpt.eventhub.catalog.application.usecase;

import ma.inpt.eventhub.catalog.application.port.EventRepository;
import ma.inpt.eventhub.catalog.application.port.EventRepository.SearchCriteria;
import ma.inpt.eventhub.catalog.domain.Event;

import java.time.LocalDate;
import java.util.List;

/** Public search over PUBLISHED events. */
public class SearchEvents {

    public static final int DEFAULT_PAGE_SIZE = 20;
    public static final int MAX_PAGE_SIZE = 100;

    public record Query(String keyword, LocalDate date, String category, String city, Integer page, Integer size) {
    }

    private final EventRepository repository;

    public SearchEvents(EventRepository repository) {
        this.repository = repository;
    }

    public List<Event> execute(Query query) {
        int page = query.page() == null ? 0 : Math.max(0, query.page());
        int size = query.size() == null ? DEFAULT_PAGE_SIZE : Math.min(MAX_PAGE_SIZE, Math.max(1, query.size()));
        return repository.searchPublished(new SearchCriteria(blankToNull(query.keyword()), query.date(),
                blankToNull(query.category()), blankToNull(query.city()), page, size));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
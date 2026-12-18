package ma.inpt.eventhub.catalog.application;

import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** The authenticated caller, as seen by the application layer. {@code id} is null for anonymous callers. */
public record Actor(String id, Set<String> roles) {

    public static final String ORGANIZER = "organizer";
    public static final String ADMIN = "admin";

    public Actor {
        roles = roles == null ? Set.of()
                : roles.stream().map(r -> r.toLowerCase(Locale.ROOT)).collect(Collectors.toUnmodifiableSet());
    }

    public static Actor anonymous() {
        return new Actor(null, Set.of());
    }

    public boolean isAuthenticated() {
        return id != null;
    }

    public boolean isAdmin() {
        return roles.contains(ADMIN);
    }

    public boolean isOrganizer() {
        return roles.contains(ORGANIZER);
    }
}
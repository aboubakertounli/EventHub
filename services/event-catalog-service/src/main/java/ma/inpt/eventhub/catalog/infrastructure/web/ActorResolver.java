package ma.inpt.eventhub.catalog.infrastructure.web;

import ma.inpt.eventhub.catalog.application.Actor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.Set;
import java.util.stream.Collectors;

/** Maps the Spring Security principal to the application layer's {@link Actor}. */
final class ActorResolver {

    private static final String ROLE_PREFIX = "ROLE_";

    private ActorResolver() {
    }

    static Actor from(Authentication authentication) {
        if (authentication instanceof JwtAuthenticationToken jwt && authentication.isAuthenticated()) {
            Set<String> roles = jwt.getAuthorities().stream()
                    .map(GrantedAuthority::getAuthority)
                    .filter(a -> a.startsWith(ROLE_PREFIX))
                    .map(a -> a.substring(ROLE_PREFIX.length()))
                    .collect(Collectors.toSet());
            return new Actor(jwt.getToken().getSubject(), roles);
        }
        return Actor.anonymous();
    }
}
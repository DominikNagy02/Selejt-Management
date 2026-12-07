package hu.unideb.inf.backend.security;

import hu.unideb.inf.backend.model.entity.UserEntity;
import hu.unideb.inf.backend.repository.UserRepository;
import hu.unideb.inf.core.enums.Role;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.Optional;

@Component
public class AuthenticatedUserProvider {

    private static final String ANONYMOUS_USER = "anonymousUser";
    private static final String ROLE_PREFIX = "ROLE_";

    private final UserRepository userRepository;

    public AuthenticatedUserProvider(UserRepository userRepository) {
        this.userRepository = Objects.requireNonNull(userRepository, "userRepository must not be null");
    }

    public record AuthenticatedActor(Long userId, String username, Role role) {
    }

    public Optional<AuthenticatedActor> findCurrentActor() {
        return resolveAuthentication().flatMap(authentication ->
                userRepository.findByUsername(authentication.getName())
                        .map(user -> new AuthenticatedActor(
                                user.getId(),
                                user.getUsername(),
                                resolveRole(user, authentication)
                        ))
        );
    }

    public AuthenticatedActor requireCurrentActor() {
        return findCurrentActor().orElseThrow(() -> new AuthenticationCredentialsNotFoundException(
                "A hitelesített felhasználó nem azonosítható."
        ));
    }

    public Optional<Long> findCurrentUserId() {
        return findCurrentActor().map(AuthenticatedActor::userId);
    }

    private Optional<Authentication> resolveAuthentication() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            return Optional.empty();
        }
        String username = authentication.getName();
        if (username == null || username.isBlank() || ANONYMOUS_USER.equals(username)) {
            return Optional.empty();
        }
        return Optional.of(authentication);
    }

    private Role resolveRole(UserEntity user, Authentication authentication) {
        if (user.getRole() != null) {
            return user.getRole();
        }
        if (authentication.getAuthorities() != null) {
            for (GrantedAuthority authority : authentication.getAuthorities()) {
                String value = authority.getAuthority();
                if (value != null && value.startsWith(ROLE_PREFIX)) {
                    try {
                        return Role.valueOf(value.substring(ROLE_PREFIX.length()));
                    } catch (IllegalArgumentException ignored) {
                        // Ignore non-WMS authorities
                    }
                }
            }
        }
        return null;
    }
}

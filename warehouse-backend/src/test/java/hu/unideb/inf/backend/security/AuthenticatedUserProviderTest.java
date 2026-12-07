package hu.unideb.inf.backend.security;

import hu.unideb.inf.backend.model.entity.UserEntity;
import hu.unideb.inf.backend.repository.UserRepository;
import hu.unideb.inf.backend.security.AuthenticatedUserProvider.AuthenticatedActor;
import hu.unideb.inf.core.enums.Role;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthenticatedUserProviderTest {

    @Mock
    private UserRepository userRepository;

    private AuthenticatedUserProvider provider;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        provider = new AuthenticatedUserProvider(userRepository);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void returnsEmptyAndThrowsOnRequireWhenUnauthenticatedOrAnonymous() {
        assertTrue(provider.findCurrentActor().isEmpty());
        assertTrue(provider.findCurrentUserId().isEmpty());
        assertThrows(AuthenticationCredentialsNotFoundException.class, () -> provider.requireCurrentActor());

        Authentication unauthenticated = mock(Authentication.class);
        when(unauthenticated.isAuthenticated()).thenReturn(false);
        SecurityContextHolder.getContext().setAuthentication(unauthenticated);
        assertTrue(provider.findCurrentActor().isEmpty());

        AnonymousAuthenticationToken anonymousToken = new AnonymousAuthenticationToken(
                "key",
                "anonymousUser",
                List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS"))
        );
        SecurityContextHolder.getContext().setAuthentication(anonymousToken);
        assertTrue(provider.findCurrentActor().isEmpty());

        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "anonymousUser",
                null,
                List.of(new SimpleGrantedAuthority("ROLE_WORKER"))
        ));
        assertTrue(provider.findCurrentActor().isEmpty());

        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "   ",
                null,
                List.of(new SimpleGrantedAuthority("ROLE_WORKER"))
        ));
        assertTrue(provider.findCurrentActor().isEmpty());

        Authentication nullNameAuth = mock(Authentication.class);
        when(nullNameAuth.isAuthenticated()).thenReturn(true);
        when(nullNameAuth.getName()).thenReturn(null);
        SecurityContextHolder.getContext().setAuthentication(nullNameAuth);
        assertTrue(provider.findCurrentActor().isEmpty());

        verifyNoInteractions(userRepository);
    }

    @Test
    void resolvesActorAndUserIdFromDatabaseWhenAuthenticated() {
        UserEntity user = new UserEntity("worker1", "hash", "Worker One", Role.WORKER, true);
        user.setId(7L);
        when(userRepository.findByUsername("worker1")).thenReturn(Optional.of(user));

        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "worker1",
                null,
                List.of(new SimpleGrantedAuthority("ROLE_WORKER"))
        ));

        AuthenticatedActor actor = provider.requireCurrentActor();
        assertEquals(7L, actor.userId());
        assertEquals("worker1", actor.username());
        assertEquals(Role.WORKER, actor.role());
        assertEquals(Optional.of(7L), provider.findCurrentUserId());
    }

    @Test
    void returnsEmptyAndThrowsOnRequireWhenUserNotFoundInDatabase() {
        when(userRepository.findByUsername("ghost")).thenReturn(Optional.empty());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "ghost",
                null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
        ));

        assertTrue(provider.findCurrentActor().isEmpty());
        assertTrue(provider.findCurrentUserId().isEmpty());
        assertThrows(AuthenticationCredentialsNotFoundException.class, () -> provider.requireCurrentActor());
    }

    @Test
    void fallsBackToGrantedAuthorityWhenUserRoleIsNull() {
        UserEntity userWithoutRole = new UserEntity("disp_fallback", "hash", "Dispatcher", null, true);
        userWithoutRole.setId(15L);
        when(userRepository.findByUsername("disp_fallback")).thenReturn(Optional.of(userWithoutRole));

        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "disp_fallback",
                null,
                List.of(
                        new SimpleGrantedAuthority("SCOPE_read"),
                        new SimpleGrantedAuthority("ROLE_UNKNOWN"),
                        new SimpleGrantedAuthority("ROLE_DISPATCHER")
                )
        ));

        AuthenticatedActor actor = provider.requireCurrentActor();
        assertEquals(15L, actor.userId());
        assertEquals(Role.DISPATCHER, actor.role());

        Authentication nullAuthoritiesAuth = mock(Authentication.class);
        when(nullAuthoritiesAuth.isAuthenticated()).thenReturn(true);
        when(nullAuthoritiesAuth.getName()).thenReturn("disp_fallback");
        when(nullAuthoritiesAuth.getAuthorities()).thenReturn(null);
        SecurityContextHolder.getContext().setAuthentication(nullAuthoritiesAuth);
        assertNull(provider.requireCurrentActor().role());

        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "disp_fallback",
                null,
                List.of(new SimpleGrantedAuthority("SCOPE_only"))
        ));
        assertNull(provider.requireCurrentActor().role());
    }
}

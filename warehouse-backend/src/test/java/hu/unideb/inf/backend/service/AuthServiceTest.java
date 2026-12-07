package hu.unideb.inf.backend.service;

import hu.unideb.inf.backend.model.entity.UserEntity;
import hu.unideb.inf.backend.repository.UserRepository;
import hu.unideb.inf.backend.security.JwtTokenService;
import hu.unideb.inf.backend.service.audit.AuditService;
import hu.unideb.inf.core.dto.LoginRequest;
import hu.unideb.inf.core.dto.LoginResponse;
import hu.unideb.inf.core.enums.Role;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private UserRepository userRepository;

    @Mock
    private JwtTokenService jwtTokenService;

    @Mock
    private AuditService auditService;

    @InjectMocks
    private AuthService authService;

    @Test
    void authenticatesReturnsLoginResponseWithJwtAndRecordsLoginAuditEvent() {
        Instant expiresAt = Instant.parse("2026-10-20T15:30:00Z");
        UserEntity entity = new UserEntity("admin", "$2a$10$hash", "Rendszer Admin", Role.ADMIN, true);
        entity.setId(1L);

        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenReturn(new UsernamePasswordAuthenticationToken("admin", null));
        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(entity));
        when(jwtTokenService.generateToken("admin", Role.ADMIN)).thenReturn("signed.jwt.token");
        when(jwtTokenService.extractExpiration("signed.jwt.token")).thenReturn(expiresAt);

        LoginResponse response = authService.login(new LoginRequest("  admin  ", "Admin123!"));

        assertEquals("signed.jwt.token", response.token());
        assertEquals("Bearer", response.tokenType());
        assertEquals(expiresAt, response.expiresAt());
        assertEquals(1L, response.userId());
        assertEquals("admin", response.username());
        assertEquals("Rendszer Admin", response.fullName());
        assertEquals(Role.ADMIN, response.role());

        verify(auditService).recordEvent("AUTH", 1L, "LOGIN", "username=admin, role=ADMIN", 1L);
    }

    @Test
    void propagatesAuthenticationExceptionsRecordsLoginFailedAndRejectsMissingUserRecord() {
        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenThrow(new DisabledException("inaktív"));

        assertThrows(DisabledException.class, () -> authService.login(new LoginRequest("worker", "Worker123!")));
        verify(auditService).recordEvent("AUTH", null, "LOGIN_FAILED", "username=worker", null);

        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenReturn(new UsernamePasswordAuthenticationToken("ghost", null));
        when(userRepository.findByUsername("ghost")).thenReturn(Optional.empty());

        assertThrows(BadCredentialsException.class, () -> authService.login(new LoginRequest("ghost", "Secret123!")));
        verify(auditService).recordEvent("AUTH", null, "LOGIN_FAILED", "username=ghost", null);
    }
}

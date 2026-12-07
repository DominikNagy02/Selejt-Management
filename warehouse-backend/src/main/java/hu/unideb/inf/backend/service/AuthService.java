package hu.unideb.inf.backend.service;

import hu.unideb.inf.backend.controller.GlobalExceptionHandler;
import hu.unideb.inf.backend.model.entity.UserEntity;
import hu.unideb.inf.backend.repository.UserRepository;
import hu.unideb.inf.backend.security.JwtTokenService;
import hu.unideb.inf.backend.service.audit.AuditService;
import hu.unideb.inf.core.dto.LoginRequest;
import hu.unideb.inf.core.dto.LoginResponse;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Objects;

@Service
public class AuthService {

    private static final String TOKEN_TYPE = "Bearer";
    private static final String AUDIT_ENTITY_TYPE = "AUTH";
    private static final String ACTION_LOGIN = "LOGIN";
    private static final String ACTION_LOGIN_FAILED = "LOGIN_FAILED";

    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final JwtTokenService jwtTokenService;
    private final AuditService auditService;

    public AuthService(
            AuthenticationManager authenticationManager,
            UserRepository userRepository,
            JwtTokenService jwtTokenService,
            AuditService auditService
    ) {
        this.authenticationManager = Objects.requireNonNull(authenticationManager, "authenticationManager must not be null");
        this.userRepository = Objects.requireNonNull(userRepository, "userRepository must not be null");
        this.jwtTokenService = Objects.requireNonNull(jwtTokenService, "jwtTokenService must not be null");
        this.auditService = Objects.requireNonNull(auditService, "auditService must not be null");
    }

    @Transactional(noRollbackFor = AuthenticationException.class)
    public LoginResponse login(LoginRequest request) {
        Objects.requireNonNull(request, "request must not be null");

        String username = request.username().trim();
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(username, request.password())
            );
        } catch (AuthenticationException ex) {
            auditService.recordEvent(AUDIT_ENTITY_TYPE, null, ACTION_LOGIN_FAILED, "username=" + username, null);
            throw ex;
        }

        UserEntity user = userRepository.findByUsername(authentication.getName())
                .orElseThrow(() -> {
                    auditService.recordEvent(AUDIT_ENTITY_TYPE, null, ACTION_LOGIN_FAILED, "username=" + username, null);
                    return new BadCredentialsException(GlobalExceptionHandler.BAD_CREDENTIALS_DETAIL);
                });

        String token = jwtTokenService.generateToken(user.getUsername(), user.getRole());
        Instant expiresAt = jwtTokenService.extractExpiration(token);

        auditService.recordEvent(
                AUDIT_ENTITY_TYPE,
                user.getId(),
                ACTION_LOGIN,
                "username=" + user.getUsername() + ", role=" + user.getRole(),
                user.getId()
        );

        return new LoginResponse(
                token,
                TOKEN_TYPE,
                expiresAt,
                user.getId(),
                user.getUsername(),
                user.getFullName(),
                user.getRole()
        );
    }
}

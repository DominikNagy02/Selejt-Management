package hu.unideb.inf.backend.service;

import hu.unideb.inf.backend.model.entity.UserEntity;
import hu.unideb.inf.backend.repository.UserRepository;
import hu.unideb.inf.backend.security.JwtTokenService;
import hu.unideb.inf.core.dto.LoginRequest;
import hu.unideb.inf.core.dto.LoginResponse;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Objects;

@Service
public class AuthService {

    private static final String TOKEN_TYPE = "Bearer";

    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final JwtTokenService jwtTokenService;

    public AuthService(
            AuthenticationManager authenticationManager,
            UserRepository userRepository,
            JwtTokenService jwtTokenService
    ) {
        this.authenticationManager = Objects.requireNonNull(authenticationManager, "authenticationManager must not be null");
        this.userRepository = Objects.requireNonNull(userRepository, "userRepository must not be null");
        this.jwtTokenService = Objects.requireNonNull(jwtTokenService, "jwtTokenService must not be null");
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        Objects.requireNonNull(request, "request must not be null");

        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.username(), request.password())
        );

        UserEntity user = userRepository.findByUsername(authentication.getName())
                .orElseThrow(() -> new BadCredentialsException("Hibás felhasználónév vagy jelszó."));

        String token = jwtTokenService.generateToken(user.getUsername(), user.getRole());
        Instant expiresAt = jwtTokenService.extractExpiration(token);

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

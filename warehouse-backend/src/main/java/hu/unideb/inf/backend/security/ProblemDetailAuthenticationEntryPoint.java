package hu.unideb.inf.backend.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import hu.unideb.inf.backend.controller.GlobalExceptionHandler;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;

public class ProblemDetailAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private static final String ERROR_CODE = "unauthorized";
    private static final String ERROR_TITLE = "Unauthorized";
    private static final String ERROR_DETAIL = "Hitelesítés szükséges a kért erőforrás eléréséhez.";

    private final ObjectMapper objectMapper;
    private final Clock clock;

    public ProblemDetailAuthenticationEntryPoint(ObjectMapper objectMapper, Clock clock) {
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Override
    public void commence(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException authException
    ) throws IOException {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.UNAUTHORIZED, ERROR_DETAIL);
        problemDetail.setType(URI.create(GlobalExceptionHandler.ERROR_URI_PREFIX + ERROR_CODE));
        problemDetail.setTitle(ERROR_TITLE);
        problemDetail.setInstance(URI.create(request.getRequestURI()));
        problemDetail.setProperty("timestamp", Instant.now(clock));

        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getWriter(), problemDetail);
    }
}

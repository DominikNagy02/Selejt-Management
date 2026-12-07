package hu.unideb.inf.backend.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import hu.unideb.inf.backend.controller.GlobalExceptionHandler;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;

public class ProblemDetailAccessDeniedHandler implements AccessDeniedHandler {

    private static final String ERROR_CODE = "forbidden";
    private static final String ERROR_TITLE = "Forbidden";
    private static final String ERROR_DETAIL = "Nincs jogosultsága a kért művelet végrehajtásához.";

    private final ObjectMapper objectMapper;
    private final Clock clock;

    public ProblemDetailAccessDeniedHandler(ObjectMapper objectMapper, Clock clock) {
        this.objectMapper = Objects.requireNonNull(objectMapper, "objectMapper must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Override
    public void handle(
            HttpServletRequest request,
            HttpServletResponse response,
            AccessDeniedException accessDeniedException
    ) throws IOException {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.FORBIDDEN, ERROR_DETAIL);
        problemDetail.setType(URI.create(GlobalExceptionHandler.ERROR_URI_PREFIX + ERROR_CODE));
        problemDetail.setTitle(ERROR_TITLE);
        problemDetail.setInstance(URI.create(request.getRequestURI()));
        problemDetail.setProperty("timestamp", Instant.now(clock));

        response.setStatus(HttpStatus.FORBIDDEN.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getWriter(), problemDetail);
    }
}

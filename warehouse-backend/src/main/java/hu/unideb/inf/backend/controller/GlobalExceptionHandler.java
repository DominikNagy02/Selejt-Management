package hu.unideb.inf.backend.controller;

import hu.unideb.inf.backend.security.ProblemDetailAccessDeniedHandler;
import hu.unideb.inf.backend.security.ProblemDetailAuthenticationEntryPoint;
import hu.unideb.inf.core.exception.ShelfCapacityExceededException;
import hu.unideb.inf.core.exception.WmsBusinessException;
import jakarta.persistence.OptimisticLockException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    public static final String ERROR_URI_PREFIX = "https://smartwms.hu/errors/";
    public static final String VALIDATION_ERROR_CODE = "validation-failed";
    public static final String VALIDATION_ERROR_TITLE = "Validation Failed";
    public static final String VALIDATION_ERROR_DETAIL = "A kérés adatai érvénytelenek.";
    public static final String OPTIMISTIC_LOCK_ERROR_CODE = "optimistic-lock-conflict";
    public static final String OPTIMISTIC_LOCK_ERROR_TITLE = "Optimistic Lock Conflict";
    public static final String OPTIMISTIC_LOCK_ERROR_DETAIL =
            "Az erőforrás időközben módosult. Kérjük, frissítse az adatokat és próbálja újra.";
    public static final String DATA_INTEGRITY_ERROR_CODE = "data-integrity-violation";
    public static final String DATA_INTEGRITY_ERROR_TITLE = "Data Integrity Violation";
    public static final String DATA_INTEGRITY_ERROR_DETAIL =
            "Adatintegritási ütközés miatt a művelet nem hajtható végre.";
    public static final String BAD_CREDENTIALS_DETAIL = "Hibás felhasználónév vagy jelszó.";
    public static final String MALFORMED_REQUEST_CODE = "malformed-request";
    public static final String MALFORMED_REQUEST_TITLE = "Malformed Request";
    public static final String MALFORMED_REQUEST_DETAIL =
            "A kérés törzse nem olvasható vagy hibás JSON formátumú.";
    public static final String INVALID_PARAMETER_CODE = "invalid-parameter";
    public static final String INVALID_PARAMETER_TITLE = "Invalid Request Parameter";
    public static final String NOT_FOUND_CODE = "not-found";
    public static final String NOT_FOUND_TITLE = "Not Found";
    public static final String METHOD_NOT_ALLOWED_CODE = "method-not-allowed";
    public static final String METHOD_NOT_ALLOWED_TITLE = "Method Not Allowed";
    public static final String INTERNAL_ERROR_CODE = "internal-error";
    public static final String INTERNAL_ERROR_TITLE = "Internal Server Error";
    public static final String INTERNAL_ERROR_DETAIL = "Váratlan szerverhiba történt.";

    private final Clock clock;

    public GlobalExceptionHandler(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @ExceptionHandler(AuthenticationException.class)
    public ProblemDetail handleAuthenticationException(
            AuthenticationException ex,
            HttpServletRequest request
    ) {
        return problem(
                HttpStatus.UNAUTHORIZED,
                ProblemDetailAuthenticationEntryPoint.ERROR_CODE,
                ProblemDetailAuthenticationEntryPoint.ERROR_TITLE,
                BAD_CREDENTIALS_DETAIL,
                request
        );
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleAccessDeniedException(
            AccessDeniedException ex,
            HttpServletRequest request
    ) {
        return problem(
                HttpStatus.FORBIDDEN,
                ProblemDetailAccessDeniedHandler.ERROR_CODE,
                ProblemDetailAccessDeniedHandler.ERROR_TITLE,
                ProblemDetailAccessDeniedHandler.ERROR_DETAIL,
                request
        );
    }

    @ExceptionHandler({OptimisticLockingFailureException.class, OptimisticLockException.class})
    public ProblemDetail handleOptimisticLockingFailure(
            Exception ex,
            HttpServletRequest request
    ) {
        return problem(
                HttpStatus.CONFLICT,
                OPTIMISTIC_LOCK_ERROR_CODE,
                OPTIMISTIC_LOCK_ERROR_TITLE,
                OPTIMISTIC_LOCK_ERROR_DETAIL,
                request
        );
    }

    @ExceptionHandler(ShelfCapacityExceededException.class)
    public ProblemDetail handleShelfCapacityExceeded(
            ShelfCapacityExceededException ex,
            HttpServletRequest request
    ) {
        ProblemDetail pd = handleBusinessException(ex, request);
        pd.setProperty("shelfCode", ex.getShelfCode());
        pd.setProperty("violations", ex.getViolations());
        return pd;
    }

    @ExceptionHandler(WmsBusinessException.class)
    public ProblemDetail handleBusinessException(
            WmsBusinessException ex,
            HttpServletRequest request
    ) {
        HttpStatus status = HttpStatus.valueOf(ex.getHttpStatus());
        return problem(status, ex.getErrorCode(), ex.getTitle(), ex.getMessage(), request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidationErrors(
            MethodArgumentNotValidException ex,
            HttpServletRequest request
    ) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            errors.putIfAbsent(
                    fieldError.getField(),
                    fieldError.getDefaultMessage() != null ? fieldError.getDefaultMessage() : "Invalid value"
            );
        }

        ProblemDetail pd = problem(
                HttpStatus.BAD_REQUEST,
                VALIDATION_ERROR_CODE,
                VALIDATION_ERROR_TITLE,
                VALIDATION_ERROR_DETAIL,
                request
        );
        pd.setProperty("errors", errors);
        return pd;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleMalformedRequest(
            HttpMessageNotReadableException ex,
            HttpServletRequest request
    ) {
        return problem(
                HttpStatus.BAD_REQUEST,
                MALFORMED_REQUEST_CODE,
                MALFORMED_REQUEST_TITLE,
                MALFORMED_REQUEST_DETAIL,
                request
        );
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ProblemDetail handleMissingRequestParameter(
            MissingServletRequestParameterException ex,
            HttpServletRequest request
    ) {
        return problem(
                HttpStatus.BAD_REQUEST,
                INVALID_PARAMETER_CODE,
                INVALID_PARAMETER_TITLE,
                "Hiányzó kötelező paraméter: " + ex.getParameterName(),
                request
        );
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail handleTypeMismatch(
            MethodArgumentTypeMismatchException ex,
            HttpServletRequest request
    ) {
        return problem(
                HttpStatus.BAD_REQUEST,
                INVALID_PARAMETER_CODE,
                INVALID_PARAMETER_TITLE,
                "Érvénytelen paraméterérték: " + ex.getName(),
                request
        );
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ProblemDetail handleIllegalArgument(
            IllegalArgumentException ex,
            HttpServletRequest request
    ) {
        String detail = ex.getMessage() != null && !ex.getMessage().isBlank()
                ? ex.getMessage()
                : VALIDATION_ERROR_DETAIL;
        return problem(
                HttpStatus.BAD_REQUEST,
                INVALID_PARAMETER_CODE,
                INVALID_PARAMETER_TITLE,
                detail,
                request
        );
    }

    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    public ProblemDetail handleNotFound(
            Exception ex,
            HttpServletRequest request
    ) {
        return problem(
                HttpStatus.NOT_FOUND,
                NOT_FOUND_CODE,
                NOT_FOUND_TITLE,
                "A kért végpont vagy oldal nem található: " + request.getRequestURI(),
                request
        );
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrityViolation(
            DataIntegrityViolationException ex,
            HttpServletRequest request
    ) {
        log.warn("Data integrity violation on {} {}: {}", request.getMethod(), request.getRequestURI(), ex.getMessage());
        return problem(
                HttpStatus.CONFLICT,
                DATA_INTEGRITY_ERROR_CODE,
                DATA_INTEGRITY_ERROR_TITLE,
                DATA_INTEGRITY_ERROR_DETAIL,
                request
        );
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail handleConstraintViolation(
            ConstraintViolationException ex,
            HttpServletRequest request
    ) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (ConstraintViolation<?> violation : ex.getConstraintViolations()) {
            String path = violation.getPropertyPath() != null ? violation.getPropertyPath().toString() : "parameter";
            String message = violation.getMessage() != null ? violation.getMessage() : "Invalid value";
            errors.putIfAbsent(path, message);
        }

        ProblemDetail pd = problem(
                HttpStatus.BAD_REQUEST,
                VALIDATION_ERROR_CODE,
                VALIDATION_ERROR_TITLE,
                VALIDATION_ERROR_DETAIL,
                request
        );
        pd.setProperty("errors", errors);
        return pd;
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ProblemDetail> handleMethodNotAllowed(
            HttpRequestMethodNotSupportedException ex,
            HttpServletRequest request
    ) {
        ProblemDetail pd = problem(
                HttpStatus.METHOD_NOT_ALLOWED,
                METHOD_NOT_ALLOWED_CODE,
                METHOD_NOT_ALLOWED_TITLE,
                "A HTTP metódus nem támogatott ezen a végponton: " + ex.getMethod(),
                request
        );
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON);
        Set<HttpMethod> supportedMethods = ex.getSupportedHttpMethods();
        if (supportedMethods != null && !supportedMethods.isEmpty()) {
            builder.allow(supportedMethods.toArray(HttpMethod[]::new));
        }
        return builder.body(pd);
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpectedException(
            Exception ex,
            HttpServletRequest request
    ) {
        log.error("Unexpected error handling {} {}", request.getMethod(), request.getRequestURI(), ex);
        return problem(
                HttpStatus.INTERNAL_SERVER_ERROR,
                INTERNAL_ERROR_CODE,
                INTERNAL_ERROR_TITLE,
                INTERNAL_ERROR_DETAIL,
                request
        );
    }

    private ProblemDetail problem(
            HttpStatus status,
            String code,
            String title,
            String detail,
            HttpServletRequest request
    ) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setType(URI.create(ERROR_URI_PREFIX + code));
        pd.setTitle(title);
        pd.setInstance(URI.create(request.getRequestURI()));
        pd.setProperty("timestamp", Instant.now(clock));
        return pd;
    }
}

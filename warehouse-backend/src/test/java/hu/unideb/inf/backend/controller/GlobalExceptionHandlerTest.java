package hu.unideb.inf.backend.controller;

import hu.unideb.inf.core.enums.TaskStatus;
import hu.unideb.inf.core.exception.InsufficientStockException;
import hu.unideb.inf.core.exception.InvalidTaskStateException;
import hu.unideb.inf.core.exception.ReservationConflictException;
import hu.unideb.inf.core.exception.ResourceNotFoundException;
import hu.unideb.inf.core.exception.ShelfCapacityExceededException;
import jakarta.persistence.OptimisticLockException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.core.MethodParameter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = GlobalExceptionHandlerTest.TestErrorController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({GlobalExceptionHandler.class, GlobalExceptionHandlerTest.TestErrorController.class, GlobalExceptionHandlerTest.FixedClockConfig.class})
@ActiveProfiles("test")
class GlobalExceptionHandlerTest {

    private static final Instant FIXED_INSTANT = Instant.parse("2026-10-20T14:30:00Z");

    @Autowired
    private MockMvc mockMvc;

    @TestConfiguration
    static class FixedClockConfig {

        @Bean
        @Primary
        Clock testClock() {
            return Clock.fixed(FIXED_INSTANT, ZoneOffset.UTC);
        }
    }

    @Test
    void mapsShelfCapacityExceededTo409ProblemDetailWithViolations() throws Exception {
        mockMvc.perform(post("/api/v1/inventory/inbound"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/shelf-capacity-exceeded"))
                .andExpect(jsonPath("$.title").value("Shelf Capacity Exceeded"))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail").value(
                        "A polc (S-04-12) teherbírása meghaladná a maximális 500 kg-ot. Számított új súly: 540 kg."
                ))
                .andExpect(jsonPath("$.instance").value("/api/v1/inventory/inbound"))
                .andExpect(jsonPath("$.timestamp").value("2026-10-20T14:30:00Z"))
                .andExpect(jsonPath("$.shelfCode").value("S-04-12"))
                .andExpect(jsonPath("$.violations[0].dimension").value("weight"))
                .andExpect(jsonPath("$.violations[0].unit").value("kg"));
    }

    @Test
    void mapsReservationConflictTo409ProblemDetail() throws Exception {
        mockMvc.perform(post("/api/v1/tasks/reserve"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/reservation-conflict"))
                .andExpect(jsonPath("$.title").value("Reservation Conflict"))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail").value(
                        "A készlettétel (#884) nem foglalható le: kért mennyiség 20, még elérhető 5."
                ))
                .andExpect(jsonPath("$.instance").value("/api/v1/tasks/reserve"))
                .andExpect(jsonPath("$.timestamp").value("2026-10-20T14:30:00Z"));
    }

    @Test
    void mapsInsufficientStockTo409ProblemDetail() throws Exception {
        mockMvc.perform(post("/api/v1/inventory/transfer"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/insufficient-stock"))
                .andExpect(jsonPath("$.title").value("Insufficient Stock"))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail").value(
                        "Nincs elegendő elérhető készlet a termékből (SKU-100). Kért mennyiség: 50, elérhető: 12."
                ))
                .andExpect(jsonPath("$.instance").value("/api/v1/inventory/transfer"))
                .andExpect(jsonPath("$.timestamp").value("2026-10-20T14:30:00Z"));
    }

    @Test
    void mapsResourceNotFoundTo404ProblemDetail() throws Exception {
        mockMvc.perform(get("/api/v1/shelves/45"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/resource-not-found"))
                .andExpect(jsonPath("$.title").value("Resource Not Found"))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value(
                        "A keresett Shelf erőforrás nem található (azonosító: 45)."
                ))
                .andExpect(jsonPath("$.instance").value("/api/v1/shelves/45"))
                .andExpect(jsonPath("$.timestamp").value("2026-10-20T14:30:00Z"));
    }

    @Test
    void mapsInvalidTaskStateTo409ProblemDetail() throws Exception {
        mockMvc.perform(post("/api/v1/tasks/12/accept"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/invalid-task-state"))
                .andExpect(jsonPath("$.title").value("Invalid Task State"))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail").value(
                        "A feladat (#12) COMPLETED állapotból nem vihető IN_PROGRESS állapotba."
                ))
                .andExpect(jsonPath("$.instance").value("/api/v1/tasks/12/accept"))
                .andExpect(jsonPath("$.timestamp").value("2026-10-20T14:30:00Z"));
    }

    @Test
    void mapsOptimisticLockingFailureTo409ProblemDetail() throws Exception {
        mockMvc.perform(post("/api/v1/test/optimistic-lock"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/optimistic-lock-conflict"))
                .andExpect(jsonPath("$.title").value("Optimistic Lock Conflict"))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail").value(
                        "Az erőforrás időközben módosult. Kérjük, frissítse az adatokat és próbálja újra."
                ))
                .andExpect(jsonPath("$.instance").value("/api/v1/test/optimistic-lock"))
                .andExpect(jsonPath("$.timestamp").value("2026-10-20T14:30:00Z"));

        mockMvc.perform(post("/api/v1/test/jpa-optimistic-lock"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/optimistic-lock-conflict"))
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void mapsMethodArgumentNotValidTo400ProblemDetailWithFieldErrors() throws Exception {
        String invalidJson = """
                {
                  "batchNumber": "",
                  "quantity": -5
                }
                """;

        mockMvc.perform(post("/api/v1/inventory/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/validation-failed"))
                .andExpect(jsonPath("$.title").value("Validation Failed"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value("A kérés adatai érvénytelenek."))
                .andExpect(jsonPath("$.instance").value("/api/v1/inventory/validate"))
                .andExpect(jsonPath("$.timestamp").value("2026-10-20T14:30:00Z"))
                .andExpect(jsonPath("$.errors.batchNumber").isNotEmpty())
                .andExpect(jsonPath("$.errors.quantity").isNotEmpty());
    }

    @Test
    void mapsMalformedJsonTo400ProblemDetail() throws Exception {
        mockMvc.perform(post("/api/v1/inventory/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{broken-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/malformed-request"))
                .andExpect(jsonPath("$.title").value("Malformed Request"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").value("A kérés törzse nem olvasható vagy hibás JSON formátumú."))
                .andExpect(jsonPath("$.instance").value("/api/v1/inventory/validate"))
                .andExpect(jsonPath("$.timestamp").value("2026-10-20T14:30:00Z"));
    }

    @Test
    void mapsInvalidMissingAndMismatchedParametersTo400ProblemDetail() throws Exception {
        mockMvc.perform(get("/api/v1/test/param-error").param("quantity", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/invalid-parameter"))
                .andExpect(jsonPath("$.title").value("Invalid Request Parameter"))
                .andExpect(jsonPath("$.detail").value("quantity must be greater than 0"));

        mockMvc.perform(get("/api/v1/test/param-error").param("quantity", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/invalid-parameter"))
                .andExpect(jsonPath("$.detail").value("A kérés adatai érvénytelenek."));

        mockMvc.perform(get("/api/v1/test/param-error"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/invalid-parameter"))
                .andExpect(jsonPath("$.detail").value("Hiányzó kötelező paraméter: quantity"));

        mockMvc.perform(get("/api/v1/test/param-error").param("quantity", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/invalid-parameter"))
                .andExpect(jsonPath("$.detail").value("Érvénytelen paraméterérték: quantity"));
    }

    @Test
    void mapsMissingRouteTo404ProblemDetail() throws Exception {
        mockMvc.perform(get("/admin/non-existent-page"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/not-found"))
                .andExpect(jsonPath("$.title").value("Not Found"))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value("A kért végpont vagy oldal nem található: /admin/non-existent-page"))
                .andExpect(jsonPath("$.instance").value("/admin/non-existent-page"))
                .andExpect(jsonPath("$.timestamp").value("2026-10-20T14:30:00Z"));
    }

    @Test
    void mapsUnsupportedHttpMethodTo405ProblemDetail() throws Exception {
        mockMvc.perform(delete("/api/v1/unexpected-error"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string(HttpHeaders.ALLOW, containsString("GET")))
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/method-not-allowed"))
                .andExpect(jsonPath("$.title").value("Method Not Allowed"))
                .andExpect(jsonPath("$.status").value(405))
                .andExpect(jsonPath("$.detail").value("A HTTP metódus nem támogatott ezen a végponton: DELETE"))
                .andExpect(jsonPath("$.instance").value("/api/v1/unexpected-error"))
                .andExpect(jsonPath("$.timestamp").value("2026-10-20T14:30:00Z"));

        GlobalExceptionHandler handler = new GlobalExceptionHandler(Clock.fixed(FIXED_INSTANT, ZoneOffset.UTC));
        ResponseEntity<ProblemDetail> withoutSupported = handler.handleMethodNotAllowed(
                new HttpRequestMethodNotSupportedException("PATCH"),
                new MockHttpServletRequest("PATCH", "/api/v1/test")
        );
        assertEquals(405, withoutSupported.getStatusCode().value());
    }

    @Test
    void mapsAuthenticationAccessDeniedAndDataIntegrityExceptionsToRfc7807ProblemDetails() throws Exception {
        mockMvc.perform(get("/api/v1/test/bad-credentials"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/unauthorized"))
                .andExpect(jsonPath("$.title").value("Unauthorized"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").value("Hibás felhasználónév vagy jelszó."));

        mockMvc.perform(get("/api/v1/test/disabled-account"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/unauthorized"))
                .andExpect(jsonPath("$.detail").value("Hibás felhasználónév vagy jelszó."));

        mockMvc.perform(get("/api/v1/test/access-denied"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/forbidden"))
                .andExpect(jsonPath("$.title").value("Forbidden"))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.detail").value("Nincs jogosultsága a kért művelet végrehajtásához."));

        mockMvc.perform(post("/api/v1/test/data-integrity"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/data-integrity-violation"))
                .andExpect(jsonPath("$.title").value("Data Integrity Violation"))
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void mapsDataIntegrityAndConstraintViolationsCleanly() throws Exception {
        mockMvc.perform(post("/api/v1/test/data-integrity"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/data-integrity-violation"))
                .andExpect(jsonPath("$.title").value("Data Integrity Violation"))
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.detail").value("Adatintegritási ütközés miatt a művelet nem hajtható végre."));

        mockMvc.perform(post("/api/v1/test/constraint-violation"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/validation-failed"))
                .andExpect(jsonPath("$.title").value("Validation Failed"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.errors.reason").value("size must be between 0 and 500"));
    }

    @Test
    void handlesEdgeCasesInConstraintViolationAndMethodNotAllowed() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler(Clock.fixed(FIXED_INSTANT, ZoneOffset.UTC));
        MockHttpServletRequest request = new MockHttpServletRequest("DELETE", "/api/v1/items");

        ResponseEntity<ProblemDetail> noAllowedMethods = handler.handleMethodNotAllowed(
                new HttpRequestMethodNotSupportedException("DELETE"),
                request
        );
        assertEquals(405, noAllowedMethods.getStatusCode().value());
        assertNull(noAllowedMethods.getHeaders().getFirst("Allow"));

        @SuppressWarnings("unchecked")
        ConstraintViolation<Object> nullFieldsViolation = mock(ConstraintViolation.class);
        when(nullFieldsViolation.getPropertyPath()).thenReturn(null);
        when(nullFieldsViolation.getMessage()).thenReturn(null);
        ProblemDetail pd = handler.handleConstraintViolation(
                new ConstraintViolationException(Set.of(nullFieldsViolation)),
                request
        );
        assertEquals(400, pd.getStatus());
        @SuppressWarnings("unchecked")
        Map<String, String> errors = (Map<String, String>) pd.getProperties().get("errors");
        assertEquals("Invalid value", errors.get("parameter"));
    }

    @Test
    void mapsUnexpectedExceptionTo500ProblemDetailWithoutLeakingDetails() throws Exception {
        mockMvc.perform(get("/api/v1/unexpected-error"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/internal-error"))
                .andExpect(jsonPath("$.title").value("Internal Server Error"))
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.detail").value("Váratlan szerverhiba történt."))
                .andExpect(jsonPath("$.instance").value("/api/v1/unexpected-error"))
                .andExpect(jsonPath("$.timestamp").value("2026-10-20T14:30:00Z"));
    }

    @Test
    void fallsBackToDefaultMessageWhenFieldErrorMessageIsNull() throws Exception {
        GlobalExceptionHandler handler = new GlobalExceptionHandler(Clock.systemUTC());
        assertThrows(NullPointerException.class, () -> new GlobalExceptionHandler(null));

        TestPayload target = new TestPayload("", 0);
        BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(target, "testPayload");
        bindingResult.addError(new FieldError("testPayload", "batchNumber", null));

        Method method = TestErrorController.class.getDeclaredMethod("validate", TestPayload.class);
        MethodParameter parameter = new MethodParameter(method, 0);
        MethodArgumentNotValidException exception = new MethodArgumentNotValidException(parameter, bindingResult);

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/inventory/validate");
        ProblemDetail problemDetail = handler.handleValidationErrors(exception, request);

        assertEquals(400, problemDetail.getStatus());
        assertNotNull(problemDetail.getProperties());
        @SuppressWarnings("unchecked")
        Map<String, String> errors = (Map<String, String>) problemDetail.getProperties().get("errors");
        assertEquals("Invalid value", errors.get("batchNumber"));
    }

    @RestController
    static class TestErrorController {

        @PostMapping("/api/v1/inventory/inbound")
        public void inboundCapacityExceeded() {
            throw new ShelfCapacityExceededException(
                    "S-04-12",
                    new BigDecimal("500"),
                    new BigDecimal("540"),
                    "kg"
            );
        }

        @PostMapping("/api/v1/tasks/reserve")
        public void reservationConflict() {
            throw new ReservationConflictException(884L, 20, 5);
        }

        @PostMapping("/api/v1/inventory/transfer")
        public void insufficientStock() {
            throw new InsufficientStockException("SKU-100", 50, 12);
        }

        @GetMapping("/api/v1/shelves/{id}")
        public void shelfNotFound(@PathVariable("id") Long id) {
            throw ResourceNotFoundException.of("Shelf", id);
        }

        @PostMapping("/api/v1/tasks/{id}/accept")
        public void invalidTaskState(@PathVariable("id") Long id) {
            throw new InvalidTaskStateException(id, TaskStatus.COMPLETED, TaskStatus.IN_PROGRESS);
        }

        @PostMapping("/api/v1/test/optimistic-lock")
        public void optimisticLock() {
            throw new ObjectOptimisticLockingFailureException("InventoryItem", 1L);
        }

        @PostMapping("/api/v1/test/jpa-optimistic-lock")
        public void jpaOptimisticLock() {
            throw new OptimisticLockException("Row was updated or deleted by another transaction");
        }

        @PostMapping("/api/v1/inventory/validate")
        public void validate(@Valid @RequestBody TestPayload payload) {
            // Validated by Spring MVC before method body executes
        }

        @GetMapping("/api/v1/test/param-error")
        public void paramError(@RequestParam("quantity") int quantity) {
            if (quantity == 0) {
                throw new IllegalArgumentException("quantity must be greater than 0");
            }
            if (quantity < 0) {
                throw new IllegalArgumentException("   ");
            }
        }

        @GetMapping("/api/v1/unexpected-error")
        public void unexpectedError() {
            throw new IllegalStateException("Sensitive internal database stack trace detail");
        }

        @PostMapping("/api/v1/test/data-integrity")
        public void dataIntegrity() {
            throw new DataIntegrityViolationException("Unique constraint violation on raw_table_col");
        }

        @PostMapping("/api/v1/test/constraint-violation")
        public void constraintViolation() {
            @SuppressWarnings("unchecked")
            ConstraintViolation<Object> violation = mock(ConstraintViolation.class);
            Path path = mock(Path.class);
            when(path.toString()).thenReturn("reason");
            when(violation.getPropertyPath()).thenReturn(path);
            when(violation.getMessage()).thenReturn("size must be between 0 and 500");
            Set<ConstraintViolation<?>> set = new LinkedHashSet<>();
            set.add(violation);
            throw new ConstraintViolationException(set);
        }

        @GetMapping("/api/v1/test/bad-credentials")
        public void badCredentials() {
            throw new BadCredentialsException("Bad credentials");
        }

        @GetMapping("/api/v1/test/disabled-account")
        public void disabledAccount() {
            throw new DisabledException("Disabled");
        }

        @GetMapping("/api/v1/test/access-denied")
        public void accessDenied() {
            throw new AccessDeniedException("Denied");
        }
    }

    record TestPayload(
            @NotBlank String batchNumber,
            @Positive int quantity
    ) {
    }
}

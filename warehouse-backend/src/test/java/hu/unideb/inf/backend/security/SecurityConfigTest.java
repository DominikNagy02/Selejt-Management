package hu.unideb.inf.backend.security;

import hu.unideb.inf.backend.config.SecurityConfig;
import hu.unideb.inf.backend.controller.GlobalExceptionHandler;
import hu.unideb.inf.core.enums.Role;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.stereotype.Controller;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {SecurityConfigTest.TestApiController.class, SecurityConfigTest.TestAdminController.class})
@Import({
        SecurityConfig.class,
        GlobalExceptionHandler.class,
        SecurityConfigTest.TestApiController.class,
        SecurityConfigTest.TestAdminController.class,
        SecurityConfigTest.FixedClockConfig.class
})
class SecurityConfigTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private JwtAuthenticationFilter jwtAuthenticationFilter;

    @Autowired
    private AuthenticationManager authenticationManager;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void allowsPublicLoginEndpointWithoutAuthentication() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login"))
                .andExpect(status().isOk())
                .andExpect(content().string("login-ok"));
    }

    @Test
    void returns401ProblemDetailWhenApiRequestHasNoOrInvalidToken() throws Exception {
        mockMvc.perform(get("/api/v1/users"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/unauthorized"))
                .andExpect(jsonPath("$.title").value("Unauthorized"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").value("Hitelesítés szükséges a kért erőforrás eléréséhez."))
                .andExpect(jsonPath("$.instance").value("/api/v1/users"))
                .andExpect(jsonPath("$.timestamp").value("2026-10-20T14:30:00Z"));

        mockMvc.perform(get("/api/v1/users")
                        .header(HttpHeaders.AUTHORIZATION, "Basic dXNlcjpwYXNz"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/unauthorized"));
    }

    @Test
    void returns403ProblemDetailWhenRoleIsInsufficientForApiEndpoint() throws Exception {
        String workerToken = jwtTokenService.generateToken("worker", Role.WORKER);

        mockMvc.perform(get("/api/v1/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + workerToken))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/forbidden"))
                .andExpect(jsonPath("$.title").value("Forbidden"))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.detail").value("Nincs jogosultsága a kért művelet végrehajtásához."))
                .andExpect(jsonPath("$.instance").value("/api/v1/users"))
                .andExpect(jsonPath("$.timestamp").value("2026-10-20T14:30:00Z"));
    }

    @Test
    void enforcesRoleMatrixAcrossApiEndpointsWithJwt() throws Exception {
        String adminToken = jwtTokenService.generateToken("admin", Role.ADMIN);
        String dispatcherToken = jwtTokenService.generateToken("dispatcher", Role.DISPATCHER);
        String workerToken = jwtTokenService.generateToken("worker", Role.WORKER);

        mockMvc.perform(get("/api/v1/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(content().string("users-ok"));

        mockMvc.perform(get("/api/v1/warehouses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + dispatcherToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/warehouses")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + dispatcherToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/tasks/my-tasks")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + workerToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/tasks/my-tasks")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + dispatcherToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/audit-log")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + dispatcherToken))
                .andExpect(status().isOk())
                .andExpect(content().string("audit-log-ok"));

        mockMvc.perform(get("/api/v1/audit-log/events")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + dispatcherToken))
                .andExpect(status().isOk())
                .andExpect(content().string("audit-events-ok"));

        mockMvc.perform(get("/api/v1/audit-log")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + workerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/forbidden"));

        mockMvc.perform(get("/api/v1/audit-log/events")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + workerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/forbidden"));

        mockMvc.perform(get("/api/v1/reports/inventory-summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + dispatcherToken))
                .andExpect(status().isOk())
                .andExpect(content().string("reports-ok"));

        mockMvc.perform(get("/api/v1/reports/inventory-summary")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + workerToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void mapsPreAuthorizeAccessDeniedTo403ProblemDetailInsteadOf500() throws Exception {
        String adminToken = jwtTokenService.generateToken("admin", Role.ADMIN);
        String workerToken = jwtTokenService.generateToken("worker", Role.WORKER);

        mockMvc.perform(get("/api/v1/method-secured")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(content().string("method-admin-ok"));

        mockMvc.perform(get("/api/v1/method-secured")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + workerToken))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/forbidden"))
                .andExpect(jsonPath("$.title").value("Forbidden"))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.detail").value("Nincs jogosultsága a kért művelet végrehajtásához."))
                .andExpect(jsonPath("$.instance").value("/api/v1/method-secured"))
                .andExpect(jsonPath("$.timestamp").value("2026-10-20T14:30:00Z"));

        mockMvc.perform(get("/api/v1/method-secured"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/unauthorized"))
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void redirectsAnonymousAdminWebRequestToLogin() throws Exception {
        mockMvc.perform(get("/admin/dashboard"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", "http://localhost/login"));
    }

    @Test
    @WithMockUser(roles = "DISPATCHER")
    void allowsDispatcherOnAdminWebRoutes() throws Exception {
        mockMvc.perform(get("/admin/dashboard"))
                .andExpect(status().isOk())
                .andExpect(content().string("admin-ok"));
    }

    @Test
    @WithMockUser(roles = "WORKER")
    void deniesWorkerOnAdminWebRoutes() throws Exception {
        mockMvc.perform(get("/admin/dashboard"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void allowsAdminOnAdminUsersWebRoute() throws Exception {
        mockMvc.perform(get("/admin/users"))
                .andExpect(status().isOk())
                .andExpect(content().string("admin-users-ok"));
    }

    @Test
    @WithMockUser(roles = "DISPATCHER")
    void deniesDispatcherOnAdminUsersWebRoute() throws Exception {
        mockMvc.perform(get("/admin/users"))
                .andExpect(status().isForbidden());
    }

    @Test
    void preservesExistingAuthenticationInSecurityContextAndExposesAuthenticationManager() throws Exception {
        assertNotNull(authenticationManager);

        UsernamePasswordAuthenticationToken existing = new UsernamePasswordAuthenticationToken(
                "already-auth",
                null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
        );
        SecurityContextHolder.getContext().setAuthentication(existing);

        String workerToken = jwtTokenService.generateToken("worker", Role.WORKER);
        HttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/users");
        ((MockHttpServletRequest) request).addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + workerToken);
        HttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain = mock(FilterChain.class);

        jwtAuthenticationFilter.doFilter(request, response, filterChain);

        assertEquals("already-auth", SecurityContextHolder.getContext().getAuthentication().getName());
        verify(filterChain).doFilter(request, response);
    }

    @RestController
    static class TestApiController {

        @PostMapping("/api/v1/auth/login")
        public String login() {
            return "login-ok";
        }

        @GetMapping("/api/v1/users")
        public String users() {
            return "users-ok";
        }

        @GetMapping("/api/v1/warehouses")
        public String listWarehouses() {
            return "warehouses-ok";
        }

        @PostMapping("/api/v1/warehouses")
        public String createWarehouse() {
            return "warehouse-created";
        }

        @GetMapping("/api/v1/tasks/my-tasks")
        public String myTasks() {
            return "my-tasks-ok";
        }

        @GetMapping("/api/v1/audit-log")
        public String auditLog() {
            return "audit-log-ok";
        }

        @GetMapping("/api/v1/audit-log/events")
        public String auditEvents() {
            return "audit-events-ok";
        }

        @GetMapping("/api/v1/reports/inventory-summary")
        public String reportsSummary() {
            return "reports-ok";
        }

        @GetMapping("/api/v1/method-secured")
        @PreAuthorize("hasRole('ADMIN')")
        public String methodSecured() {
            return "method-admin-ok";
        }
    }

    @Controller
    static class TestAdminController {

        @GetMapping("/admin/dashboard")
        @ResponseBody
        public String dashboard() {
            return "admin-ok";
        }

        @GetMapping("/admin/users")
        @ResponseBody
        public String adminUsers() {
            return "admin-users-ok";
        }
    }

    @TestConfiguration
    static class FixedClockConfig {

        @Bean
        @Primary
        public Clock fixedClock() {
            return Clock.fixed(Instant.parse("2026-10-20T14:30:00Z"), ZoneOffset.UTC);
        }
    }
}

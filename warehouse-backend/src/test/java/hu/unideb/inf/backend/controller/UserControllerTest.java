package hu.unideb.inf.backend.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import hu.unideb.inf.backend.config.SecurityConfig;
import hu.unideb.inf.backend.security.JwtTokenService;
import hu.unideb.inf.backend.service.UserService;
import hu.unideb.inf.core.dto.PageResponse;
import hu.unideb.inf.core.dto.UserCreateRequest;
import hu.unideb.inf.core.dto.UserResponse;
import hu.unideb.inf.core.dto.UserUpdateRequest;
import hu.unideb.inf.core.enums.Role;
import hu.unideb.inf.core.exception.DuplicateResourceException;
import hu.unideb.inf.core.exception.ResourceNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = UserController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, UserControllerTest.FixedClockConfig.class})
class UserControllerTest {

    private static final Instant NOW = Instant.parse("2026-10-20T14:30:00Z");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtTokenService jwtTokenService;

    @MockBean
    private UserService userService;

    @Test
    void returns401ForAnonymousAccessToUsersApi() throws Exception {
        mockMvc.perform(get("/api/v1/users"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/unauthorized"))
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void returns403ForWorkerAndDispatcherAccessToUsersApi() throws Exception {
        String workerToken = jwtTokenService.generateToken("worker", Role.WORKER);
        String dispatcherToken = jwtTokenService.generateToken("dispatcher", Role.DISPATCHER);

        mockMvc.perform(get("/api/v1/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + workerToken))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/forbidden"))
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(post("/api/v1/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + dispatcherToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UserCreateRequest("newuser", "Secret123!", "New User", Role.WORKER, true)
                        )))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/forbidden"));
    }

    @Test
    void allowsAdminToListFilterGetCreateAndUpdateUsers() throws Exception {
        String adminToken = jwtTokenService.generateToken("admin", Role.ADMIN);
        UserResponse workerDto = new UserResponse(2L, "worker", "Kovács Béla", Role.WORKER, true, NOW, NOW);

        when(userService.getUsers(eq("kov"), eq(Role.WORKER), any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(workerDto), 0, 20, 1, 1, true, true));
        when(userService.getUserById(2L)).thenReturn(workerDto);
        when(userService.createUser(any(UserCreateRequest.class)))
                .thenReturn(new UserResponse(3L, "newuser", "Új Dolgozó", Role.DISPATCHER, true, NOW, NOW));
        when(userService.updateUser(eq(2L), any(UserUpdateRequest.class)))
                .thenReturn(new UserResponse(2L, "worker", "Kovács Béla Jr.", Role.DISPATCHER, false, NOW, NOW));

        mockMvc.perform(get("/api/v1/users")
                        .param("search", "kov")
                        .param("role", "WORKER")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].username").value("worker"))
                .andExpect(jsonPath("$.content[0].role").value("WORKER"))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20));

        verify(userService).getUsers("kov", Role.WORKER, PageRequest.of(0, 20));

        mockMvc.perform(get("/api/v1/users/2")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(2));

        mockMvc.perform(post("/api/v1/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UserCreateRequest("newuser", "Password123!", "Új Dolgozó", Role.DISPATCHER, true)
                        )))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(3))
                .andExpect(jsonPath("$.username").value("newuser"));

        mockMvc.perform(put("/api/v1/users/2")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UserUpdateRequest("Kovács Béla Jr.", null, Role.DISPATCHER, false)
                        )))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Kovács Béla Jr."))
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void returns409OnDuplicateUsernameAnd404OnMissingUser() throws Exception {
        String adminToken = jwtTokenService.generateToken("admin", Role.ADMIN);

        when(userService.createUser(any(UserCreateRequest.class)))
                .thenThrow(DuplicateResourceException.of("User", "username", "admin"));
        when(userService.getUserById(999L))
                .thenThrow(ResourceNotFoundException.of("User", 999L));

        mockMvc.perform(post("/api/v1/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new UserCreateRequest("admin", "Password123!", "Admin", Role.ADMIN, true)
                        )))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/duplicate-resource"))
                .andExpect(jsonPath("$.status").value(409));

        mockMvc.perform(get("/api/v1/users/999")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/resource-not-found"))
                .andExpect(jsonPath("$.status").value(404));
    }

    @TestConfiguration
    static class FixedClockConfig {

        @Bean
        @Primary
        public Clock fixedClock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }
}

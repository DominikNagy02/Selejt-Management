package hu.unideb.inf.backend.service;

import hu.unideb.inf.backend.controller.GlobalExceptionHandler;
import hu.unideb.inf.backend.model.entity.UserEntity;
import hu.unideb.inf.backend.repository.AuditEventRepository;
import hu.unideb.inf.backend.repository.UserRepository;
import hu.unideb.inf.core.enums.Role;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "wms.scheduling.enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthLoginIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private AuditEventRepository auditEventRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        auditEventRepository.deleteAll();
        userRepository.deleteAll();

        userRepository.saveAndFlush(new UserEntity(
                "active_worker",
                passwordEncoder.encode("Worker123!"),
                "Aktív Dolgozó",
                Role.WORKER,
                true
        ));
        userRepository.saveAndFlush(new UserEntity(
                "inactive_worker",
                passwordEncoder.encode("Worker123!"),
                "Inaktív Dolgozó",
                Role.WORKER,
                false
        ));
    }

    @AfterEach
    void cleanUp() {
        auditEventRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    @DisplayName("POST /api/v1/auth/login returns 401 with unified OWASP message and persists LOGIN_FAILED for inactive and unknown users")
    void loginRejectsInactiveUnknownAndBadPasswordWithUnified401AndAuditLog() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"inactive_worker\",\"password\":\"Worker123!\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value(GlobalExceptionHandler.BAD_CREDENTIALS_DETAIL));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"unknown_user\",\"password\":\"Worker123!\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value(GlobalExceptionHandler.BAD_CREDENTIALS_DETAIL));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"active_worker\",\"password\":\"WrongPass!\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value(GlobalExceptionHandler.BAD_CREDENTIALS_DETAIL));

        assertThat(auditEventRepository.findAll())
                .filteredOn(e -> "AUTH".equals(e.getEntityType()) && "LOGIN_FAILED".equals(e.getAction()))
                .hasSize(3);
    }

    @Test
    @DisplayName("POST /api/v1/auth/login succeeds for active user and persists LOGIN audit event")
    void loginSucceedsForActiveUserAndPersistsAuditLog() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"active_worker\",\"password\":\"Worker123!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.username").value("active_worker"))
                .andExpect(jsonPath("$.role").value("WORKER"));

        assertThat(auditEventRepository.findAll())
                .filteredOn(e -> "AUTH".equals(e.getEntityType()) && "LOGIN".equals(e.getAction()))
                .hasSize(1);
    }
}

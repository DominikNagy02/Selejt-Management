package hu.unideb.inf.backend.controller.web;

import hu.unideb.inf.backend.config.ClockConfig;
import hu.unideb.inf.backend.service.facade.AdminViewFacade;
import hu.unideb.inf.core.dto.UserCreateRequest;
import hu.unideb.inf.core.dto.UserResponse;
import hu.unideb.inf.core.enums.Role;
import hu.unideb.inf.core.exception.ForbiddenOperationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(AdminUserController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(ClockConfig.class)
class AdminUserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AdminViewFacade adminViewFacade;

    private UserResponse adminUser;
    private UserResponse dispatcherUser;
    private UserResponse workerUser;

    @BeforeEach
    void setUp() {
        Instant now = Instant.parse("2026-10-01T08:00:00Z");
        adminUser = new UserResponse(1L, "admin", "Rendszer Adminisztrátor", Role.ADMIN, true, now, now);
        dispatcherUser = new UserResponse(2L, "dispatcher", "Központi Diszpécser", Role.DISPATCHER, true, now, now);
        workerUser = new UserResponse(3L, "worker", "Raktári Operátor", Role.WORKER, false, now, now);

        given(adminViewFacade.getCurrentUsername()).willReturn("Adminisztrátor");
        given(adminViewFacade.getCurrentUserRole()).willReturn("Diszpécser");
        given(adminViewFacade.getUsers()).willReturn(List.of(adminUser, dispatcherUser, workerUser));
    }

    @Test
    @DisplayName("GET /admin/users should return 200 OK and render user table with role badges")
    void listUsers_shouldReturn200AndRenderUsers() throws Exception {
        mockMvc.perform(get("/admin/users"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/users/list"))
                .andExpect(model().attribute("activeMenu", "users"))
                .andExpect(model().attribute("totalUsers", 3))
                .andExpect(model().attribute("activeUsers", 2L))
                .andExpect(model().attributeExists("userCreateRequest", "roles"))
                .andExpect(content().string(containsString("admin")))
                .andExpect(content().string(containsString("dispatcher")))
                .andExpect(content().string(containsString("worker")))
                .andExpect(content().string(containsString("ADMIN")))
                .andExpect(content().string(containsString("DISPATCHER")))
                .andExpect(content().string(containsString("WORKER")));
    }

    @Test
    @DisplayName("POST /admin/users with valid data should create user and redirect (302)")
    void createUser_withValidData_shouldRedirect() throws Exception {
        UserResponse created = new UserResponse(
                4L, "kiss.peter", "Kiss Péter", Role.WORKER, true, Instant.now(), Instant.now()
        );
        given(adminViewFacade.createUser(any(UserCreateRequest.class))).willReturn(created);

        mockMvc.perform(post("/admin/users")
                        .param("username", "kiss.peter")
                        .param("fullName", "Kiss Péter")
                        .param("password", "Secret123!")
                        .param("role", "WORKER")
                        .param("active", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/users"))
                .andExpect(flash().attributeExists("successMessage"));

        verify(adminViewFacade).createUser(any(UserCreateRequest.class));
    }

    @Test
    @DisplayName("POST /admin/users with invalid data should return form with validation errors")
    void createUser_withInvalidData_shouldReturnValidationErrors() throws Exception {
        mockMvc.perform(post("/admin/users")
                        .param("username", "")
                        .param("fullName", "")
                        .param("password", "short"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/users/list"))
                .andExpect(model().hasErrors())
                .andExpect(model().attributeHasFieldErrors(
                        "userCreateRequest", "username", "fullName", "password", "role"
                ));

        verify(adminViewFacade, never()).createUser(any());
    }

    @Test
    @DisplayName("POST /admin/users with duplicate username should display errorMessage")
    void createUser_withDuplicateUsername_shouldShowErrorMessage() throws Exception {
        given(adminViewFacade.createUser(any(UserCreateRequest.class)))
                .willThrow(new IllegalArgumentException("A felhasználónév már foglalt: admin"));

        mockMvc.perform(post("/admin/users")
                        .param("username", "admin")
                        .param("fullName", "Duplikált Admin")
                        .param("password", "Secret123!")
                        .param("role", "ADMIN")
                        .param("active", "true"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/users/list"))
                .andExpect(model().attribute("errorMessage", "A felhasználónév már foglalt: admin"))
                .andExpect(content().string(containsString("A felhasználónév már foglalt: admin")));
    }

    @Test
    @DisplayName("POST /admin/users/{id}/toggle should toggle active status and redirect (302)")
    void toggleUserActive_shouldRedirectWithFlashMessage() throws Exception {
        UserResponse deactivated = new UserResponse(
                1L, "admin", "Rendszer Adminisztrátor", Role.ADMIN, false, Instant.now(), Instant.now()
        );
        given(adminViewFacade.toggleUserActive(1L)).willReturn(deactivated).willReturn(adminUser);

        mockMvc.perform(post("/admin/users/1/toggle"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/users"))
                .andExpect(flash().attribute("successMessage", "Felhasználói fiók sikeresen inaktiválva: admin"));

        mockMvc.perform(post("/admin/users/1/toggle"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/users"))
                .andExpect(flash().attribute("successMessage", "Felhasználói fiók sikeresen aktiválva: admin"));

        verify(adminViewFacade, times(2)).toggleUserActive(1L);
    }

    @Test
    @DisplayName("POST /admin/users/{id}/toggle when self-deactivation is forbidden should redirect with flash errorMessage")
    void toggleUserActive_whenForbiddenOperation_shouldRedirectWithFlashError() throws Exception {
        String message = "A saját fiók inaktiválása nem engedélyezett.";
        given(adminViewFacade.toggleUserActive(1L)).willThrow(new ForbiddenOperationException(message));

        mockMvc.perform(post("/admin/users/1/toggle"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/users"))
                .andExpect(flash().attribute("errorMessage", message));
    }
}

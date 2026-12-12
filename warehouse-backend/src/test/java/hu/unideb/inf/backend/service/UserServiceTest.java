package hu.unideb.inf.backend.service;

import hu.unideb.inf.backend.model.entity.UserEntity;
import hu.unideb.inf.backend.repository.UserRepository;
import hu.unideb.inf.backend.service.audit.AuditService;
import hu.unideb.inf.core.dto.PageResponse;
import hu.unideb.inf.core.dto.UserCreateRequest;
import hu.unideb.inf.core.dto.UserResponse;
import hu.unideb.inf.core.dto.UserUpdateRequest;
import hu.unideb.inf.core.enums.Role;
import hu.unideb.inf.core.exception.DuplicateResourceException;
import hu.unideb.inf.core.exception.ForbiddenOperationException;
import hu.unideb.inf.core.exception.ResourceNotFoundException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private AuditService auditService;

    @InjectMocks
    private UserService userService;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void listsAndFiltersUsersByRoleAndSearchTerm() {
        UserEntity admin = buildUser(1L, "admin", "Rendszer Admin", Role.ADMIN, true);
        UserEntity worker1 = buildUser(2L, "worker1", "Kovács Béla", Role.WORKER, true);
        UserEntity worker2 = buildUser(3L, "szabo", "Szabó Anna", Role.WORKER, false);

        when(userRepository.findAll()).thenReturn(List.of(admin, worker1, worker2));
        when(userRepository.findByRole(Role.WORKER)).thenReturn(List.of(worker1, worker2));

        PageResponse<UserResponse> allUnpaged = userService.getUsers(null, null, Pageable.unpaged());
        assertEquals(3, allUnpaged.content().size());
        assertEquals(3L, allUnpaged.totalElements());

        PageResponse<UserResponse> allNullPageable = userService.getUsers(null, null, null);
        assertEquals(3, allNullPageable.content().size());

        PageResponse<UserResponse> workersUnpaged = userService.getUsers("   ", Role.WORKER, Pageable.unpaged());
        assertEquals(2, workersUnpaged.content().size());

        PageResponse<UserResponse> workersPaged = userService.getUsers(null, Role.WORKER, PageRequest.of(0, 1));
        assertEquals(1, workersPaged.content().size());
        assertEquals(2L, workersPaged.totalElements());
        assertEquals(2, workersPaged.totalPages());
        assertTrue(workersPaged.first());
        assertFalse(workersPaged.last());

        assertEquals(
                List.of("worker1"),
                userService.getUsers("kov", null, Pageable.unpaged()).content().stream().map(UserResponse::username).toList()
        );
        assertEquals(
                List.of("szabo"),
                userService.getUsers("SZAB", Role.WORKER, Pageable.unpaged()).content().stream().map(UserResponse::username).toList()
        );
    }

    @Test
    void paginatesUsersAtDatabaseLevelWhenUnfilteredAndPaged() {
        UserEntity admin = buildUser(1L, "admin", "Rendszer Admin", Role.ADMIN, true);
        UserEntity worker1 = buildUser(2L, "worker1", "Kovács Béla", Role.WORKER, true);
        Pageable pageable = PageRequest.of(0, 2);

        when(userRepository.findAll(pageable)).thenReturn(new PageImpl<>(List.of(admin, worker1), pageable, 5));

        PageResponse<UserResponse> page = userService.getUsers(null, null, pageable);
        assertEquals(2, page.content().size());
        assertEquals(0, page.page());
        assertEquals(2, page.size());
        assertEquals(5L, page.totalElements());
        assertEquals(3, page.totalPages());
        assertTrue(page.first());
        assertFalse(page.last());

        PageResponse<UserResponse> blankSearchPage = userService.getUsers("   ", null, pageable);
        assertEquals(2, blankSearchPage.content().size());
        verify(userRepository, never()).findAll();
    }

    @Test
    void getsUserByIdOrThrowsResourceNotFound() {
        UserEntity worker = buildUser(2L, "worker", "Kovács Béla", Role.WORKER, true);
        when(userRepository.findById(2L)).thenReturn(Optional.of(worker));
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertEquals("worker", userService.getUserById(2L).username());
        assertThrows(ResourceNotFoundException.class, () -> userService.getUserById(99L));
    }

    @Test
    void createsUserWithTrimmedUsernameEncodedPasswordDefaultActiveAndAuditEvent() {
        UserEntity actor = buildUser(1L, "admin", "Rendszer Admin", Role.ADMIN, true);
        authenticateAs("admin");
        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(actor));
        when(userRepository.existsByUsername("jdoe")).thenReturn(false);
        when(passwordEncoder.encode("Secret123!")).thenReturn("$2a$10$encoded");
        when(userRepository.save(any(UserEntity.class))).thenAnswer(invocation -> {
            UserEntity saved = invocation.getArgument(0);
            saved.setId(10L);
            return saved;
        });

        UserResponse created = userService.createUser(
                new UserCreateRequest("  jdoe ", "Secret123!", "  John Doe ", Role.DISPATCHER, null)
        );
        assertEquals(10L, created.id());
        assertEquals("jdoe", created.username());
        assertEquals("John Doe", created.fullName());
        assertTrue(created.active());
        verify(auditService).recordEvent("USER", 10L, "CREATE", "username=jdoe, role=DISPATCHER, active=true", 1L);

        SecurityContextHolder.clearContext();
        UserResponse inactive = userService.createUser(
                new UserCreateRequest("jdoe", "Secret123!", "John Doe", Role.WORKER, false)
        );
        assertFalse(inactive.active());
        verify(auditService).recordEvent("USER", 10L, "CREATE", "username=jdoe, role=WORKER, active=false", null);
    }

    @Test
    void rejectsDuplicateUsernameOnCreate() {
        when(userRepository.existsByUsername("admin")).thenReturn(true);

        DuplicateResourceException ex = assertThrows(
                DuplicateResourceException.class,
                () -> userService.createUser(new UserCreateRequest("admin", "Secret123!", "Admin", Role.ADMIN, true))
        );

        assertEquals(409, ex.getHttpStatus());
        assertEquals("duplicate-resource", ex.getErrorCode());
        assertEquals("User", ex.getResourceType());
        assertEquals("username", ex.getField());
        assertEquals("admin", ex.getValue());
        verify(auditService, never()).recordEvent(any(), any(), any(), any(), any());
    }

    @Test
    void updatesUserDetailsOptionalPasswordAndRecordsAuditEvent() {
        UserEntity existing = buildUser(2L, "worker", "Régi Név", Role.WORKER, true);
        when(userRepository.findById(2L)).thenReturn(Optional.of(existing));
        when(userRepository.findById(404L)).thenReturn(Optional.empty());
        when(passwordEncoder.encode("NewSecret123!")).thenReturn("$2a$10$newhash");
        when(userRepository.save(any(UserEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserResponse withoutPasswordChange = userService.updateUser(
                2L,
                new UserUpdateRequest("  Új Név ", null, Role.DISPATCHER, false)
        );
        assertEquals("Új Név", withoutPasswordChange.fullName());
        assertEquals(Role.DISPATCHER, withoutPasswordChange.role());
        assertFalse(withoutPasswordChange.active());
        assertEquals("$2a$10$oldhash", existing.getPasswordHash());
        verify(auditService).recordEvent("USER", 2L, "UPDATE", "username=worker, role=DISPATCHER, active=false", null);

        UserResponse withBlankPassword = userService.updateUser(
                2L,
                new UserUpdateRequest("Másik Név", "   ", Role.DISPATCHER, true)
        );
        assertTrue(withBlankPassword.active());
        assertEquals("$2a$10$oldhash", existing.getPasswordHash());

        userService.updateUser(2L, new UserUpdateRequest("Final Név", "NewSecret123!", Role.ADMIN, true));
        assertEquals("$2a$10$newhash", existing.getPasswordHash());

        assertThrows(
                ResourceNotFoundException.class,
                () -> userService.updateUser(404L, new UserUpdateRequest("X", null, Role.WORKER, true))
        );
    }

    @Test
    void preventsDeactivatingOrDemotingSelfAndLastActiveAdmin() {
        UserEntity admin1 = buildUser(1L, "admin1", "Első Admin", Role.ADMIN, true);
        UserEntity admin2 = buildUser(2L, "admin2", "Második Admin", Role.ADMIN, true);

        authenticateAs("admin1");
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin1));
        when(userRepository.findById(2L)).thenReturn(Optional.of(admin2));

        // Self deactivation and self demotion blocked
        assertThrows(
                ForbiddenOperationException.class,
                () -> userService.updateUser(1L, new UserUpdateRequest("Első Admin", null, Role.ADMIN, false))
        );
        assertThrows(
                ForbiddenOperationException.class,
                () -> userService.updateUser(1L, new UserUpdateRequest("Első Admin", null, Role.DISPATCHER, true))
        );

        // Last active admin deactivation and demotion blocked
        when(userRepository.countByRoleAndActiveTrue(Role.ADMIN)).thenReturn(1L);
        assertThrows(
                ForbiddenOperationException.class,
                () -> userService.updateUser(2L, new UserUpdateRequest("Második Admin", null, Role.ADMIN, false))
        );
        assertThrows(
                ForbiddenOperationException.class,
                () -> userService.updateUser(2L, new UserUpdateRequest("Második Admin", null, Role.WORKER, true))
        );

        // Allowed when at least 2 active admins exist and target is not current user
        when(userRepository.countByRoleAndActiveTrue(Role.ADMIN)).thenReturn(2L);
        when(userRepository.findByUsername("admin1")).thenReturn(Optional.of(admin1));
        when(userRepository.save(any(UserEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserResponse deactivated = userService.updateUser(
                2L,
                new UserUpdateRequest("Második Admin", null, Role.ADMIN, false)
        );
        assertFalse(deactivated.active());
        verify(auditService).recordEvent("USER", 2L, "UPDATE", "username=admin2, role=ADMIN, active=false", 1L);
    }

    private static void authenticateAs(String username) {
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                username,
                null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
        );
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private static UserEntity buildUser(Long id, String username, String fullName, Role role, boolean active) {
        UserEntity user = new UserEntity(username, "$2a$10$oldhash", fullName, role, active);
        user.setId(id);
        Instant now = Instant.parse("2026-10-20T14:30:00Z");
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        return user;
    }
}

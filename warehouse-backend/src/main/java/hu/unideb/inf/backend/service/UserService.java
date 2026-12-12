package hu.unideb.inf.backend.service;

import hu.unideb.inf.backend.model.entity.UserEntity;
import hu.unideb.inf.backend.repository.UserRepository;
import hu.unideb.inf.backend.service.audit.AuditService;
import hu.unideb.inf.backend.service.masterdata.PageMapper;
import hu.unideb.inf.core.dto.PageResponse;
import hu.unideb.inf.core.dto.UserCreateRequest;
import hu.unideb.inf.core.dto.UserResponse;
import hu.unideb.inf.core.dto.UserUpdateRequest;
import hu.unideb.inf.core.enums.Role;
import hu.unideb.inf.core.exception.DuplicateResourceException;
import hu.unideb.inf.core.exception.ForbiddenOperationException;
import hu.unideb.inf.core.exception.ResourceNotFoundException;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

@Service
public class UserService {

    private static final String AUDIT_ENTITY_TYPE = "USER";
    private static final String ACTION_CREATE = "CREATE";
    private static final String ACTION_UPDATE = "UPDATE";
    private static final String ANONYMOUS_USER = "anonymousUser";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    public UserService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            AuditService auditService
    ) {
        this.userRepository = Objects.requireNonNull(userRepository, "userRepository must not be null");
        this.passwordEncoder = Objects.requireNonNull(passwordEncoder, "passwordEncoder must not be null");
        this.auditService = Objects.requireNonNull(auditService, "auditService must not be null");
    }

    @Transactional(readOnly = true)
    public PageResponse<UserResponse> getUsers(String search, Role role, Pageable pageable) {
        boolean hasSearch = search != null && !search.isBlank();
        if (!hasSearch && role == null && pageable != null && pageable.isPaged()) {
            return PageMapper.fromPage(userRepository.findAll(pageable).map(UserService::toResponse));
        }

        List<UserEntity> users = (role != null)
                ? userRepository.findByRole(role)
                : userRepository.findAll();

        List<UserResponse> filtered;
        if (!hasSearch) {
            filtered = users.stream().map(UserService::toResponse).toList();
        } else {
            String term = search.trim().toLowerCase(Locale.ROOT);
            filtered = users.stream()
                    .filter(user -> user.getUsername().toLowerCase(Locale.ROOT).contains(term)
                            || user.getFullName().toLowerCase(Locale.ROOT).contains(term))
                    .map(UserService::toResponse)
                    .toList();
        }
        return PageMapper.paginate(filtered, pageable);
    }

    @Transactional(readOnly = true)
    public UserResponse getUserById(Long id) {
        Objects.requireNonNull(id, "id must not be null");
        UserEntity user = userRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("User", id));
        return toResponse(user);
    }

    @Transactional
    public UserResponse createUser(UserCreateRequest request) {
        Objects.requireNonNull(request, "request must not be null");

        String normalizedUsername = request.username().trim();
        if (userRepository.existsByUsername(normalizedUsername)) {
            throw DuplicateResourceException.of("User", "username", normalizedUsername);
        }

        boolean active = request.active() == null || request.active();
        UserEntity entity = new UserEntity(
                normalizedUsername,
                passwordEncoder.encode(request.password()),
                request.fullName().trim(),
                request.role(),
                active
        );

        UserEntity saved = userRepository.save(entity);
        auditService.recordEvent(
                AUDIT_ENTITY_TYPE,
                saved.getId(),
                ACTION_CREATE,
                formatUserDetails(saved),
                resolveCurrentActorId()
        );
        return toResponse(saved);
    }

    @Transactional
    public UserResponse updateUser(Long id, UserUpdateRequest request) {
        Objects.requireNonNull(id, "id must not be null");
        Objects.requireNonNull(request, "request must not be null");

        UserEntity user = userRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("User", id));

        validateAdminLockoutGuards(user, request);

        user.setFullName(request.fullName().trim());
        user.setRole(request.role());
        user.setActive(request.active());

        if (request.password() != null && !request.password().isBlank()) {
            user.setPasswordHash(passwordEncoder.encode(request.password()));
        }

        UserEntity saved = userRepository.save(user);
        auditService.recordEvent(
                AUDIT_ENTITY_TYPE,
                saved.getId(),
                ACTION_UPDATE,
                formatUserDetails(saved),
                resolveCurrentActorId()
        );
        return toResponse(saved);
    }

    private void validateAdminLockoutGuards(UserEntity user, UserUpdateRequest request) {
        boolean demotingAdmin = user.getRole() == Role.ADMIN && request.role() != Role.ADMIN;
        boolean deactivating = !request.active();

        if (isCurrentUser(user.getUsername()) && (deactivating || demotingAdmin)) {
            throw new ForbiddenOperationException(
                    "Saját felhasználói fiók nem inaktiválható és adminisztrátori szerepköre nem vonható meg."
            );
        }

        boolean losingActiveAdmin = user.getRole() == Role.ADMIN && user.isActive() && (deactivating || demotingAdmin);
        if (losingActiveAdmin && userRepository.countByRoleAndActiveTrue(Role.ADMIN) <= 1) {
            throw new ForbiddenOperationException(
                    "Az utolsó aktív adminisztrátor nem inaktiválható és szerepköre nem módosítható."
            );
        }
    }

    private boolean isCurrentUser(String username) {
        String currentUsername = resolveCurrentUsername();
        return currentUsername != null && currentUsername.equalsIgnoreCase(username);
    }

    private Long resolveCurrentActorId() {
        String currentUsername = resolveCurrentUsername();
        if (currentUsername == null) {
            return null;
        }
        return userRepository.findByUsername(currentUsername)
                .map(UserEntity::getId)
                .orElse(null);
    }

    private String resolveCurrentUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }
        String name = authentication.getName();
        if (name == null || name.isBlank() || ANONYMOUS_USER.equals(name)) {
            return null;
        }
        return name;
    }

    private static String formatUserDetails(UserEntity user) {
        return "username=" + user.getUsername() + ", role=" + user.getRole() + ", active=" + user.isActive();
    }

    private static UserResponse toResponse(UserEntity entity) {
        return new UserResponse(
                entity.getId(),
                entity.getUsername(),
                entity.getFullName(),
                entity.getRole(),
                entity.isActive(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}

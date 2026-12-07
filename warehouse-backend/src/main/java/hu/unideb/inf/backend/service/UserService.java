package hu.unideb.inf.backend.service;

import hu.unideb.inf.backend.model.entity.UserEntity;
import hu.unideb.inf.backend.repository.UserRepository;
import hu.unideb.inf.core.dto.UserCreateRequest;
import hu.unideb.inf.core.dto.UserResponse;
import hu.unideb.inf.core.dto.UserUpdateRequest;
import hu.unideb.inf.core.enums.Role;
import hu.unideb.inf.core.exception.DuplicateResourceException;
import hu.unideb.inf.core.exception.ResourceNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = Objects.requireNonNull(userRepository, "userRepository must not be null");
        this.passwordEncoder = Objects.requireNonNull(passwordEncoder, "passwordEncoder must not be null");
    }

    @Transactional(readOnly = true)
    public List<UserResponse> getUsers(String search, Role role) {
        List<UserEntity> users = (role != null)
                ? userRepository.findByRole(role)
                : userRepository.findAll();

        if (search == null || search.isBlank()) {
            return users.stream().map(UserService::toResponse).toList();
        }

        String term = search.trim().toLowerCase(Locale.ROOT);
        return users.stream()
                .filter(user -> user.getUsername().toLowerCase(Locale.ROOT).contains(term)
                        || user.getFullName().toLowerCase(Locale.ROOT).contains(term))
                .map(UserService::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public UserResponse getUserById(Long id) {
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
        return toResponse(saved);
    }

    @Transactional
    public UserResponse updateUser(Long id, UserUpdateRequest request) {
        Objects.requireNonNull(request, "request must not be null");

        UserEntity user = userRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("User", id));

        user.setFullName(request.fullName().trim());
        user.setRole(request.role());
        user.setActive(request.active());

        if (request.password() != null && !request.password().isBlank()) {
            user.setPasswordHash(passwordEncoder.encode(request.password()));
        }

        UserEntity saved = userRepository.save(user);
        return toResponse(saved);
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

package hu.unideb.inf.backend.security;

import hu.unideb.inf.backend.config.PasswordConfig;
import hu.unideb.inf.backend.model.entity.UserEntity;
import hu.unideb.inf.backend.repository.UserRepository;
import hu.unideb.inf.core.enums.Role;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomUserDetailsServiceAndPasswordTest {

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private CustomUserDetailsService userDetailsService;

    @Test
    @DisplayName("BCryptPasswordEncoder(10) jelszó hash-elés és ellenőrzés")
    void passwordConfigUsesBcryptStrength10() {
        PasswordConfig config = new PasswordConfig();
        PasswordEncoder encoder = config.passwordEncoder();

        assertInstanceOf(BCryptPasswordEncoder.class, encoder);

        String hash1 = encoder.encode("Admin123!");
        String hash2 = encoder.encode("Admin123!");

        assertTrue(hash1.startsWith("$2a$10$") || hash1.startsWith("$2b$10$"));
        assertNotEquals(hash1, hash2);
        assertTrue(encoder.matches("Admin123!", hash1));
        assertTrue(encoder.matches("Admin123!", hash2));
        assertFalse(encoder.matches("WrongPass!", hash1));
    }

    @Test
    @DisplayName("Aktív felhasználó sikeres betöltése szerepkörrel")
    void loadActiveUserReturnsUserDetailsWithRoleAuthority() {
        UserEntity admin = new UserEntity("admin", "$2a$10$hashed", "Rendszer Admin", Role.ADMIN, true);
        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(admin));

        UserDetails details = userDetailsService.loadUserByUsername("admin");

        assertEquals("admin", details.getUsername());
        assertEquals("$2a$10$hashed", details.getPassword());
        assertTrue(details.isEnabled());
        assertTrue(details.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority())));
    }

    @Test
    @DisplayName("Inaktív felhasználó betöltésekor DisabledException kivétel keletkezik")
    void loadInactiveUserThrowsDisabledException() {
        UserEntity inactiveWorker = new UserEntity("worker_old", "$2a$10$hashed", "Inaktív Dolgozó", Role.WORKER, false);
        when(userRepository.findByUsername("worker_old")).thenReturn(Optional.of(inactiveWorker));

        assertThrows(DisabledException.class, () -> userDetailsService.loadUserByUsername("worker_old"));
    }

    @Test
    @DisplayName("Nem létező felhasználó betöltésekor UsernameNotFoundException kivétel keletkezik")
    void loadUnknownUserThrowsUsernameNotFoundException() {
        when(userRepository.findByUsername("unknown")).thenReturn(Optional.empty());

        assertThrows(UsernameNotFoundException.class, () -> userDetailsService.loadUserByUsername("unknown"));
    }

    @Test
    @DisplayName("Null UserRepository esetén a konstruktor NullPointerException kivételt dob")
    void constructorRejectsNullUserRepository() {
        assertThrows(NullPointerException.class, () -> new CustomUserDetailsService(null));
    }
}

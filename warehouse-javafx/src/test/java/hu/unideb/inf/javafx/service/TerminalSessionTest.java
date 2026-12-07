package hu.unideb.inf.javafx.service;

import hu.unideb.inf.core.dto.LoginResponse;
import hu.unideb.inf.core.enums.Role;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TerminalSessionTest {

    @Test
    void startsSessionFromLoginResponseBuildsHeaderAndClears() {
        TerminalSession session = new TerminalSession();
        assertFalse(session.isAuthenticated());
        assertTrue(session.getAuthorizationHeader().isEmpty());

        LoginResponse response = new LoginResponse(
                "  jwt-123  ", "Bearer", Instant.now(),
                2L, "worker", "Raktáros Béla", Role.WORKER
        );
        session.start(response);

        assertTrue(session.isAuthenticated());
        assertEquals("jwt-123", session.getJwtToken());
        assertEquals(2L, session.getUserId());
        assertEquals("worker", session.getUsername());
        assertEquals("Raktáros Béla", session.getFullName());
        assertEquals("WORKER", session.getRole());
        assertEquals(Optional.of("Bearer jwt-123"), session.getAuthorizationHeader());

        session.clear();

        assertFalse(session.isAuthenticated());
        assertNull(session.getUserId());
        assertNull(session.getUsername());
        assertNull(session.getFullName());
        assertNull(session.getRole());
        assertTrue(session.getAuthorizationHeader().isEmpty());
    }

    @Test
    void supportsSimpleStartAndRejectsInvalidInputs() {
        TerminalSession session = new TerminalSession();
        session.start("tok-1", "admin", "ADMIN");
        assertEquals("admin", session.getFullName());

        assertThrows(IllegalArgumentException.class, () -> session.start((LoginResponse) null));
        assertThrows(IllegalArgumentException.class, () -> session.start(null, "worker", "WORKER"));
        assertThrows(IllegalArgumentException.class, () -> session.start("   ", "worker", "WORKER"));
    }
}
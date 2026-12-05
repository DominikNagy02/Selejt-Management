package hu.unideb.inf.javafx.service;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TerminalSessionTest {

    @Test
    void startsSessionBuildsBearerHeaderAndClears() {
        TerminalSession session = new TerminalSession();
        assertFalse(session.isAuthenticated());
        assertTrue(session.getAuthorizationHeader().isEmpty());

        session.start("  jwt-123  ", "worker", "WORKER");

        assertTrue(session.isAuthenticated());
        assertEquals("jwt-123", session.getJwtToken());
        assertEquals("worker", session.getUsername());
        assertEquals("WORKER", session.getRole());
        assertEquals(Optional.of("Bearer jwt-123"), session.getAuthorizationHeader());

        session.clear();

        assertFalse(session.isAuthenticated());
        assertNull(session.getUsername());
        assertNull(session.getRole());
        assertTrue(session.getAuthorizationHeader().isEmpty());
    }

    @Test
    void rejectsNullOrBlankToken() {
        TerminalSession session = new TerminalSession();

        assertThrows(IllegalArgumentException.class, () -> session.start(null, "worker", "WORKER"));
        assertThrows(IllegalArgumentException.class, () -> session.start("   ", "worker", "WORKER"));
    }
}
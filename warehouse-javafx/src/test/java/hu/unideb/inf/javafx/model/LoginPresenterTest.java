package hu.unideb.inf.javafx.model;

import hu.unideb.inf.javafx.service.ApiProblemException;
import hu.unideb.inf.javafx.service.MockWmsTerminalApi;
import hu.unideb.inf.javafx.service.TerminalSession;
import hu.unideb.inf.javafx.service.WmsTerminalApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LoginPresenterTest {

    @Mock
    private WmsTerminalApi mockApi;

    private TerminalSession session;
    private LoginPresenter presenter;

    @BeforeEach
    void setUp() {
        session = new TerminalSession();
        presenter = new LoginPresenter(new MockWmsTerminalApi(), session);
    }

    @Test
    void rejectsNullDependencies() {
        assertThrows(NullPointerException.class, () -> new LoginPresenter(null, session));
        assertThrows(NullPointerException.class, () -> new LoginPresenter(mockApi, null));
        assertThrows(NullPointerException.class, () -> presenter.setApi(null));
    }

    @Test
    void rejectsNullOrBlankCredentials() {
        assertFalse(presenter.login(null, "worker123").join().success());
        assertFalse(presenter.login("   ", "worker123").join().success());
        assertFalse(presenter.login("worker", null).join().success());
        assertFalse(presenter.login("worker", "   ").join().success());
        assertFalse(session.isAuthenticated());
    }

    @Test
    void successfulLoginStartsSession() {
        LoginPresenter.LoginOutcome outcome = presenter.login("  worker  ", "worker123").join();

        assertTrue(outcome.success());
        assertTrue(outcome.message().contains("worker"));
        assertTrue(session.isAuthenticated());
        assertEquals("worker", session.getUsername());
        assertEquals("WORKER", session.getRole());
    }

    @Test
    void unauthorized401ReturnsClearErrorMessage() {
        LoginPresenter.LoginOutcome outcome = presenter.login("worker", "hibas").join();

        assertFalse(outcome.success());
        assertTrue(outcome.message().contains("401"));
        assertFalse(session.isAuthenticated());
    }

    @Test
    void non401ApiProblemReturnsServerDetail() {
        presenter.setApi(mockApi);
        when(mockApi.login(anyString(), anyString())).thenReturn(
                CompletableFuture.failedFuture(new ApiProblemException(
                        503, "Service Unavailable", "Karbantartás folyamatban.", "about:blank", Map.of()
                ))
        );

        LoginPresenter.LoginOutcome outcome = presenter.login("worker", "worker123").join();

        assertFalse(outcome.success());
        assertEquals("Karbantartás folyamatban.", outcome.message());
    }

    @Test
    void networkFailureReturnsOfflineMessage() {
        presenter.setApi(mockApi);
        when(mockApi.login(anyString(), anyString())).thenReturn(
                CompletableFuture.failedFuture(new RuntimeException("Connection refused"))
        );

        LoginPresenter.LoginOutcome outcome = presenter.login("worker", "worker123").join();

        assertFalse(outcome.success());
        assertTrue(outcome.message().contains("nem érhető el"));
    }
}

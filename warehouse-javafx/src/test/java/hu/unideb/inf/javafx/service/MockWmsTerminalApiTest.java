package hu.unideb.inf.javafx.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MockWmsTerminalApiTest {

    private MockWmsTerminalApi api;

    @BeforeEach
    void setUp() {
        api = new MockWmsTerminalApi();
    }

    @Test
    void loginSucceedsForDemoUsersAndFailsWith401Otherwise() {
        var worker = api.login("worker", "worker123").join();
        assertEquals("WORKER", worker.role());

        var admin = api.login("admin", "admin123").join();
        assertEquals("ADMIN", admin.role());

        ApiProblemException problem = assertApiProblem(() -> api.login("worker", "rossz").join());
        assertEquals(401, problem.getStatus());
    }

    @Test
    void suggestShelvesReturnsOptionsOrEmptyForInvalidInput() {
        assertEquals(3, api.suggestShelves("5991234567890", 10).join().size());
        assertTrue(api.suggestShelves("", 10).join().isEmpty());
        assertTrue(api.suggestShelves("5991234567890", 0).join().isEmpty());
    }

    @Test
    void submitInboundHandlesSuccess400And409() {
        var ok = api.submitInbound(new WmsTerminalApi.InboundRequest(
                "5991234567890", 45L, 0, "BATCH-1", 20, LocalDate.of(2027, 12, 31)
        )).join();
        assertEquals("STORED", ok.status());
        assertEquals(20, ok.quantity());

        ApiProblemException badReq = assertApiProblem(() -> api.submitInbound(
                new WmsTerminalApi.InboundRequest("599", 45L, 0, "B1", 0, null)
        ).join());
        assertEquals(400, badReq.getStatus());

        ApiProblemException conflict = assertApiProblem(() -> api.submitInbound(
                new WmsTerminalApi.InboundRequest("599", 45L, 0, "B1", 150, null)
        ).join());
        assertEquals(409, conflict.getStatus());
    }

    @Test
    void taskLifecycleTransitionsAndRejectsInvalidStates() {
        List<WmsTerminalApi.TerminalTask> tasks = api.fetchMyTasks().join();
        assertEquals(2, tasks.size());
        assertEquals(1, tasks.get(0).priority());

        // PENDING -> COMPLETED tilos
        assertEquals(409, assertApiProblem(() -> api.completeTask(1L).join()).getStatus());

        // PENDING -> IN_PROGRESS -> COMPLETED
        assertEquals("IN_PROGRESS", api.acceptTask(1L).join().status());
        assertEquals(409, assertApiProblem(() -> api.acceptTask(1L).join()).getStatus());
        assertEquals("COMPLETED", api.completeTask(1L).join().status());

        // Nem létező feladat -> 404
        assertEquals(404, assertApiProblem(() -> api.acceptTask(999L).join()).getStatus());
        assertEquals(404, assertApiProblem(() -> api.completeTask(999L).join()).getStatus());
    }

    @Test
    void submitTransferHandlesSuccessSameLocationAnd409() {
        assertDoesNotThrow(() -> api.submitTransfer(
                new WmsTerminalApi.TransferRequest("S-01-01", 0, "S-02-01", 0, 15)
        ).join());

        ApiProblemException same = assertApiProblem(() -> api.submitTransfer(
                new WmsTerminalApi.TransferRequest("S-01-01", 1, "s-01-01", 1, 10)
        ).join());
        assertEquals(400, same.getStatus());

        ApiProblemException tooMuch = assertApiProblem(() -> api.submitTransfer(
                new WmsTerminalApi.TransferRequest("S-01-01", 0, "S-02-01", 0, 200)
        ).join());
        assertEquals(409, tooMuch.getStatus());
    }

    private ApiProblemException assertApiProblem(Runnable action) {
        CompletionException ex = assertThrows(CompletionException.class, action::run);
        return assertInstanceOf(ApiProblemException.class, ex.getCause());
    }
}
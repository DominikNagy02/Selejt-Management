package hu.unideb.inf.javafx.service;

import hu.unideb.inf.core.dto.InboundRequest;
import hu.unideb.inf.core.dto.TaskCompleteRequest;
import hu.unideb.inf.core.dto.TaskResponse;
import hu.unideb.inf.core.dto.TransferRequest;
import hu.unideb.inf.core.enums.InventoryStatus;
import hu.unideb.inf.core.enums.Role;
import hu.unideb.inf.core.enums.TaskStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CompletionException;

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
        assertEquals(Role.WORKER, worker.role());
        assertEquals("mock-jwt-worker-token", worker.token());

        var admin = api.login("admin", "admin123").join();
        assertEquals(Role.ADMIN, admin.role());

        ApiProblemException problem = assertApiProblem(() -> api.login("worker", "rossz").join());
        assertEquals(401, problem.getStatus());
    }

    @Test
    void resolvesProductByBarcodeShelfByCodeAndInventoryByShelf() {
        var product = api.findProductByBarcode("5991234567890").join();
        assertEquals(1L, product.id());
        assertEquals(404, assertApiProblem(() -> api.findProductByBarcode("unknown").join()).getStatus());
        assertEquals(404, assertApiProblem(() -> api.findProductByBarcode(null).join()).getStatus());

        var shelf = api.findShelfByCode("s-04-12").join();
        assertEquals(45L, shelf.id());
        assertEquals(404, assertApiProblem(() -> api.findShelfByCode("S-99-99").join()).getStatus());
        assertEquals(404, assertApiProblem(() -> api.findShelfByCode(null).join()).getStatus());

        var inventory = api.fetchInventoryByShelf(45L).join();
        assertEquals(1, inventory.size());
        assertEquals(501L, inventory.get(0).inventoryItemId());
    }

    @Test
    void suggestShelvesReturnsOptionsOrEmptyForInvalidInput() {
        assertEquals(3, api.suggestShelves(1L, 10).join().size());
        assertTrue(api.suggestShelves(0L, 10).join().isEmpty());
        assertTrue(api.suggestShelves(1L, 0).join().isEmpty());
    }

    @Test
    void submitInboundHandlesSuccess400And409() {
        var ok = api.submitInbound(new InboundRequest(
                1L, 45L, 0, "BATCH-1", LocalDate.of(2027, 12, 31), 20
        )).join();
        assertEquals(InventoryStatus.STORED, ok.status());
        assertEquals(20, ok.quantity());

        var fallback = api.submitInbound(new InboundRequest(
                99L, 99L, null, "BATCH-2", null, 5
        )).join();
        assertEquals(0, fallback.tierLevel());

        assertEquals(400, assertApiProblem(() -> api.submitInbound(null).join()).getStatus());
        assertEquals(400, assertApiProblem(() -> api.submitInbound(
                new InboundRequest(1L, 45L, 0, "B1", null, 0)
        ).join()).getStatus());
        assertEquals(409, assertApiProblem(() -> api.submitInbound(
                new InboundRequest(1L, 45L, 0, "B1", null, 150)
        ).join()).getStatus());
    }

    @Test
    void taskLifecycleTransitionsAndRejectsInvalidStates() {
        List<TaskResponse> tasks = api.fetchMyTasks().join();
        assertEquals(2, tasks.size());
        assertEquals(1, tasks.get(0).priority());

        TaskCompleteRequest completeReq = new TaskCompleteRequest("S-04-12", 25, "Rendben");

        assertEquals(400, assertApiProblem(() -> api.completeTask(1L, null).join()).getStatus());
        assertEquals(400, assertApiProblem(() -> api.completeTask(1L, new TaskCompleteRequest(" ", 10, null)).join()).getStatus());
        assertEquals(409, assertApiProblem(() -> api.completeTask(1L, completeReq).join()).getStatus());

        assertEquals(TaskStatus.IN_PROGRESS, api.acceptTask(1L).join().status());
        assertEquals(409, assertApiProblem(() -> api.acceptTask(1L).join()).getStatus());
        assertEquals(TaskStatus.COMPLETED, api.completeTask(1L, completeReq).join().status());

        assertEquals(404, assertApiProblem(() -> api.acceptTask(999L).join()).getStatus());
        assertEquals(404, assertApiProblem(() -> api.completeTask(999L, completeReq).join()).getStatus());
    }

    @Test
    void submitTransferHandlesSuccessValidationSameLocationAnd409() {
        var transferred = api.submitTransfer(
                new TransferRequest(501L, 11L, 0, 25L, 0, 15, "Átrendezés")
        ).join();
        assertEquals("S-02-05", transferred.shelfCode());
        assertEquals(15, transferred.quantity());

        assertEquals(400, assertApiProblem(() -> api.submitTransfer(null).join()).getStatus());
        assertEquals(400, assertApiProblem(() -> api.submitTransfer(
                new TransferRequest(501L, 11L, 1, 11L, 1, 10, "Hiba")
        ).join()).getStatus());
        assertEquals(409, assertApiProblem(() -> api.submitTransfer(
                new TransferRequest(501L, 11L, 0, 25L, 0, 200, "Túl sok")
        ).join()).getStatus());
    }

    private ApiProblemException assertApiProblem(Runnable action) {
        CompletionException ex = assertThrows(CompletionException.class, action::run);
        return assertInstanceOf(ApiProblemException.class, ex.getCause());
    }
}
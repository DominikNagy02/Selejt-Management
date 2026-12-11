package hu.unideb.inf.javafx.model;

import hu.unideb.inf.core.dto.TaskCompleteRequest;
import hu.unideb.inf.core.dto.TaskLineResponse;
import hu.unideb.inf.core.dto.TaskResponse;
import hu.unideb.inf.core.enums.TaskStatus;
import hu.unideb.inf.core.enums.TaskType;
import hu.unideb.inf.javafx.service.ApiProblemException;
import hu.unideb.inf.javafx.service.MockWmsTerminalApi;
import hu.unideb.inf.javafx.service.WmsTerminalApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TaskExecutionPresenterTest {

    @Mock
    private WmsTerminalApi mockApi;

    private TaskExecutionPresenter presenter;

    @BeforeEach
    void setUp() {
        presenter = new TaskExecutionPresenter(new MockWmsTerminalApi());
    }

    @Test
    void rejectsNullApiInConstructorAndSetter() {
        assertThrows(NullPointerException.class, () -> new TaskExecutionPresenter(null));
        assertThrows(NullPointerException.class, () -> new TaskExecutionPresenter(mockApi, null));
        assertThrows(NullPointerException.class, () -> presenter.setApi(null));
    }

    @Test
    void loadTasksPopulatesListAndPreservesSelectionOnReload() {
        var firstLoad = presenter.loadTasks().join();
        assertTrue(firstLoad.success());
        assertEquals(2, firstLoad.tasks().size());
        assertEquals(2, presenter.getTasks().size());
        assertEquals(1L, presenter.getSelectedTask().id());

        TaskResponse secondTask = presenter.getTasks().get(1);
        presenter.selectTask(secondTask);

        var reload = presenter.loadTasks().join();
        assertTrue(reload.success());
        assertEquals(2L, presenter.getSelectedTask().id());
    }

    @Test
    void loadTasksHandlesEmptyList() {
        presenter.setApi(mockApi);
        when(mockApi.fetchMyTasks()).thenReturn(CompletableFuture.completedFuture(List.of()));

        var empty = presenter.loadTasks().join();
        assertTrue(empty.success());
        assertTrue(empty.tasks().isEmpty());
        assertTrue(empty.message().contains("nincs kiosztott"));
        assertNull(presenter.getSelectedTask());
    }

    @Test
    void expectedShelfCodeResolvesByTaskTypeAndFallsBackToLines() {
        assertNull(presenter.expectedShelfCode(null));

        TaskResponse picking = task(1L, TaskType.PICKING, TaskStatus.PENDING, " S-04-12 ", "S-09-01", 10, List.of());
        assertEquals("S-04-12", presenter.expectedShelfCode(picking));

        TaskResponse pickingTargetOnly = task(2L, TaskType.PICKING, TaskStatus.PENDING, null, "S-09-01", 10, List.of());
        assertEquals("S-09-01", presenter.expectedShelfCode(pickingTargetOnly));

        TaskResponse transfer = task(3L, TaskType.TRANSFER, TaskStatus.PENDING, "S-01-01", " S-02-05 ", 10, List.of());
        assertEquals("S-02-05", presenter.expectedShelfCode(transfer));

        TaskResponse putawaySourceOnly = task(4L, TaskType.PUTAWAY, TaskStatus.PENDING, "S-01-01", " ", 10, List.of());
        assertEquals("S-01-01", presenter.expectedShelfCode(putawaySourceOnly));

        TaskLineResponse line = new TaskLineResponse(
                10L, 501L, 1L, "LOT-1",
                11L, "S-03-01", 0,
                12L, "S-03-02", 0,
                5, 0
        );
        TaskResponse scrapFromLine = task(5L, TaskType.SCRAP, TaskStatus.PENDING, null, null, 5, List.of(line));
        assertEquals("S-03-01", presenter.expectedShelfCode(scrapFromLine));

        TaskResponse putawayFromLine = task(6L, TaskType.PUTAWAY, TaskStatus.PENDING, null, null, 5, List.of(line));
        assertEquals("S-03-02", presenter.expectedShelfCode(putawayFromLine));

        TaskResponse noShelf = task(7L, TaskType.PICKING, TaskStatus.PENDING, null, null, 5, List.of());
        assertNull(presenter.expectedShelfCode(noShelf));
    }

    @Test
    void fullAcceptAndCompleteLifecycleSucceedsWithValidation() {
        // No task selected
        assertFalse(presenter.acceptSelectedTask().join().success());
        assertFalse(presenter.completeSelectedTask("S-04-12", "25", null).join().success());

        presenter.loadTasks().join();

        // PENDING task cannot be completed yet
        var prematureComplete = presenter.completeSelectedTask("S-04-12", "25", null).join();
        assertFalse(prematureComplete.success());
        assertTrue(prematureComplete.message().contains("IN_PROGRESS"));

        // Accept (PENDING -> IN_PROGRESS)
        var accepted = presenter.acceptSelectedTask().join();
        assertTrue(accepted.success());
        assertEquals(TaskStatus.IN_PROGRESS, accepted.task().status());
        assertEquals(TaskStatus.IN_PROGRESS, presenter.getSelectedTask().status());

        // Already accepted task cannot be accepted again
        assertFalse(presenter.acceptSelectedTask().join().success());

        // Validation errors on completion
        assertFalse(presenter.completeSelectedTask(null, "25", null).join().success());
        assertFalse(presenter.completeSelectedTask("   ", "25", null).join().success());

        // Shelf mismatch delegated to ShelfScanVerifier
        var mismatch = presenter.completeSelectedTask("S-99-99", "25", null).join();
        assertFalse(mismatch.success());
        assertTrue(mismatch.message().contains("Hibás polc"));
        assertTrue(mismatch.message().contains("S-04-12"));
        assertTrue(mismatch.message().contains("S-99-99"));

        assertFalse(presenter.completeSelectedTask("S-04-12", null, null).join().success());
        assertFalse(presenter.completeSelectedTask("S-04-12", "0", null).join().success());
        assertFalse(presenter.completeSelectedTask("S-04-12", "-3", null).join().success());
        assertFalse(presenter.completeSelectedTask("S-04-12", "abc", null).join().success());

        var underQty = presenter.completeSelectedTask("S-04-12", "20", null).join();
        assertFalse(underQty.success());
        assertTrue(underQty.message().contains("25 db"));
        assertTrue(underQty.message().contains("meg kell egyeznie"));

        var overQty = presenter.completeSelectedTask("S-04-12", "99", null).join();
        assertFalse(overQty.success());
        assertTrue(overQty.message().contains("25 db"));
        assertTrue(overQty.message().contains("meg kell egyeznie"));

        // Successful completion with lowercase shelf code and exact quantity (25 == 25)
        var completed = presenter.completeSelectedTask("  s-04-12 ", "25", "  Rendben  ").join();
        assertTrue(completed.success());
        assertNotNull(completed.task());
        assertEquals(TaskStatus.COMPLETED, completed.task().status());
        assertEquals(TaskStatus.COMPLETED, presenter.getSelectedTask().status());
    }

    @Test
    void completeNormalizesRequestAndHandlesApiAndNetworkErrors() {
        presenter.setApi(mockApi);

        // Network failure while loading tasks
        when(mockApi.fetchMyTasks())
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("Connection refused")));
        var loadErr = presenter.loadTasks().join();
        assertFalse(loadErr.success());
        assertTrue(loadErr.message().contains("Szerver nem érhető el"));

        // 409 conflict while accepting task
        TaskResponse pending = task(10L, TaskType.PICKING, TaskStatus.PENDING, "S-01-01", null, 5, List.of());
        presenter.selectTask(pending);
        when(mockApi.acceptTask(10L)).thenReturn(CompletableFuture.failedFuture(new ApiProblemException(
                409, "Conflict", "Már másik raktáros átvette.", "about:blank", Map.of()
        )));
        var acceptErr = presenter.acceptSelectedTask().join();
        assertFalse(acceptErr.success());
        assertTrue(acceptErr.message().contains("409"));

        // Successful completion with blank note normalized to null
        TaskResponse inProgress = task(10L, TaskType.PICKING, TaskStatus.IN_PROGRESS, "S-01-01", null, 5, List.of());
        TaskResponse completedResp = task(10L, TaskType.PICKING, TaskStatus.COMPLETED, "S-01-01", null, 5, List.of());
        presenter.selectTask(inProgress);
        when(mockApi.completeTask(eq(10L), any(TaskCompleteRequest.class)))
                .thenReturn(CompletableFuture.completedFuture(completedResp));

        var ok = presenter.completeSelectedTask("s-01-01", "5", "   ").join();
        assertTrue(ok.success());

        ArgumentCaptor<TaskCompleteRequest> captor = ArgumentCaptor.forClass(TaskCompleteRequest.class);
        verify(mockApi).completeTask(eq(10L), captor.capture());
        assertEquals("S-01-01", captor.getValue().scannedShelfCode());
        assertEquals(5, captor.getValue().completedQuantity());
        assertNull(captor.getValue().note());

        // Task without expected shelf code skips shelf comparison and completes cleanly
        TaskResponse noExpectedShelf = task(11L, TaskType.PICKING, TaskStatus.IN_PROGRESS, null, null, 5, List.of());
        TaskResponse noShelfCompleted = task(11L, TaskType.PICKING, TaskStatus.COMPLETED, null, null, 5, List.of());
        presenter.selectTask(noExpectedShelf);
        when(mockApi.completeTask(eq(11L), any(TaskCompleteRequest.class)))
                .thenReturn(CompletableFuture.completedFuture(noShelfCompleted));
        assertTrue(presenter.completeSelectedTask("S-ANY-01", "5", null).join().success());

        // Non-409 API error (503) during completion
        presenter.selectTask(inProgress);
        when(mockApi.completeTask(anyLong(), any(TaskCompleteRequest.class)))
                .thenReturn(CompletableFuture.failedFuture(new ApiProblemException(
                        503, "Service Unavailable", "Szerver túlterhelt", "about:blank", Map.of()
                )));
        var completeErr = presenter.completeSelectedTask("S-01-01", "5", "OK").join();
        assertFalse(completeErr.success());
        assertEquals("Szerver túlterhelt", completeErr.message());
    }

    private TaskResponse task(
            Long id,
            TaskType type,
            TaskStatus status,
            String fromShelf,
            String toShelf,
            int quantity,
            List<TaskLineResponse> lines
    ) {
        Instant now = Instant.now();
        return new TaskResponse(
                id, type, status, 1,
                1L, "SKU-1", 501L,
                11L, fromShelf, 0,
                12L, toShelf, 0,
                quantity, null, null,
                2L, "worker", 1L, "admin",
                null, lines,
                now, null, null, now
        );
    }
}

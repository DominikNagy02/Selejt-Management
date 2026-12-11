package hu.unideb.inf.javafx.model;

import hu.unideb.inf.core.dto.TaskCompleteRequest;
import hu.unideb.inf.core.dto.TaskLineResponse;
import hu.unideb.inf.core.dto.TaskResponse;
import hu.unideb.inf.core.enums.TaskStatus;
import hu.unideb.inf.core.enums.TaskType;
import hu.unideb.inf.javafx.input.ShelfScanVerifier;
import hu.unideb.inf.javafx.service.ApiProblemException;
import hu.unideb.inf.javafx.service.WmsTerminalApi;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

public class TaskExecutionPresenter {

    public record TaskListOutcome(boolean success, List<TaskResponse> tasks, String message) {
        public static TaskListOutcome ok(List<TaskResponse> tasks) {
            String msg = tasks.isEmpty()
                    ? "Jelenleg nincs kiosztott feladat."
                    : tasks.size() + " feladat betöltve.";
            return new TaskListOutcome(true, tasks, msg);
        }

        public static TaskListOutcome fail(String message) {
            return new TaskListOutcome(false, List.of(), message);
        }
    }

    public record TaskActionOutcome(boolean success, TaskResponse task, String message) {
        public static TaskActionOutcome ok(TaskResponse task, String message) {
            return new TaskActionOutcome(true, task, message);
        }

        public static TaskActionOutcome fail(String message) {
            return new TaskActionOutcome(false, null, message);
        }
    }

    private WmsTerminalApi api;
    private final ShelfScanVerifier shelfScanVerifier;
    private final List<TaskResponse> tasks = new ArrayList<>();
    private TaskResponse selectedTask;

    public TaskExecutionPresenter(WmsTerminalApi api) {
        this(api, new ShelfScanVerifier());
    }

    public TaskExecutionPresenter(WmsTerminalApi api, ShelfScanVerifier shelfScanVerifier) {
        this.api = Objects.requireNonNull(api, "api must not be null");
        this.shelfScanVerifier = Objects.requireNonNull(shelfScanVerifier, "shelfScanVerifier must not be null");
    }

    public void setApi(WmsTerminalApi api) {
        this.api = Objects.requireNonNull(api, "api must not be null");
    }

    public List<TaskResponse> getTasks() {
        return Collections.unmodifiableList(tasks);
    }

    public TaskResponse getSelectedTask() {
        return selectedTask;
    }

    public void selectTask(TaskResponse task) {
        this.selectedTask = task;
    }

    public String expectedShelfCode(TaskResponse task) {
        if (task == null) {
            return null;
        }
        boolean preferTarget = task.taskType() == TaskType.PUTAWAY || task.taskType() == TaskType.TRANSFER;
        if (preferTarget) {
            if (isPresent(task.toShelfCode())) {
                return task.toShelfCode().trim();
            }
            if (isPresent(task.fromShelfCode())) {
                return task.fromShelfCode().trim();
            }
        } else {
            if (isPresent(task.fromShelfCode())) {
                return task.fromShelfCode().trim();
            }
            if (isPresent(task.toShelfCode())) {
                return task.toShelfCode().trim();
            }
        }
        if (task.lines() != null) {
            for (TaskLineResponse line : task.lines()) {
                String candidate = preferTarget ? line.toShelfCode() : line.fromShelfCode();
                if (isPresent(candidate)) {
                    return candidate.trim();
                }
            }
        }
        return null;
    }

    public CompletableFuture<TaskListOutcome> loadTasks() {
        return api.fetchMyTasks()
                .thenApply(fetched -> {
                    tasks.clear();
                    if (fetched != null) {
                        tasks.addAll(fetched);
                    }
                    syncSelectionAfterReload();
                    return TaskListOutcome.ok(List.copyOf(tasks));
                })
                .exceptionally(ex -> TaskListOutcome.fail(formatError(ex, "Nem sikerült betölteni a feladatokat.")));
    }

    public CompletableFuture<TaskActionOutcome> acceptSelectedTask() {
        if (selectedTask == null) {
            return CompletableFuture.completedFuture(TaskActionOutcome.fail("Válassz ki egy feladatot a listából."));
        }
        if (selectedTask.status() != TaskStatus.PENDING) {
            return CompletableFuture.completedFuture(
                    TaskActionOutcome.fail("Csak PENDING állapotú feladat fogadható el.")
            );
        }

        return api.acceptTask(selectedTask.id())
                .thenApply(updated -> {
                    replaceTask(updated);
                    return TaskActionOutcome.ok(updated, "Feladat #" + updated.id() + " elfogadva (IN_PROGRESS).");
                })
                .exceptionally(ex -> TaskActionOutcome.fail(formatError(ex, "A feladat elfogadása sikertelen.")));
    }

    public CompletableFuture<TaskActionOutcome> completeSelectedTask(
            String scannedShelfCode,
            String quantityText,
            String note
    ) {
        if (selectedTask == null) {
            return CompletableFuture.completedFuture(TaskActionOutcome.fail("Válassz ki egy feladatot a listából."));
        }
        if (selectedTask.status() != TaskStatus.IN_PROGRESS) {
            return CompletableFuture.completedFuture(
                    TaskActionOutcome.fail("Csak IN_PROGRESS állapotú feladat zárható le. Előbb fogadd el a feladatot.")
            );
        }
        if (!isPresent(scannedShelfCode)) {
            return CompletableFuture.completedFuture(
                    TaskActionOutcome.fail("A polc vonalkódjának beolvasása kötelező.")
            );
        }

        String expected = expectedShelfCode(selectedTask);
        if (expected != null) {
            ShelfScanVerifier.VerificationResult verification =
                    shelfScanVerifier.verify(expected, scannedShelfCode);
            if (!verification.matched()) {
                return CompletableFuture.completedFuture(
                        TaskActionOutcome.fail(verification.errorMessage())
                );
            }
        }

        String normalizedScan = scannedShelfCode.trim().toUpperCase(Locale.ROOT);
        int completedQuantity = parsePositiveInt(quantityText);
        if (completedQuantity <= 0) {
            return CompletableFuture.completedFuture(
                    TaskActionOutcome.fail("A teljesített mennyiségnek pozitív egész számnak kell lennie.")
            );
        }
        if (selectedTask.quantity() > 0 && completedQuantity != selectedTask.quantity()) {
            return CompletableFuture.completedFuture(
                    TaskActionOutcome.fail("A teljesített mennyiségnek meg kell egyeznie a feladat mennyiségével ("
                            + selectedTask.quantity() + " db).")
            );
        }

        String cleanNote = isPresent(note) ? note.trim() : null;
        TaskCompleteRequest request = new TaskCompleteRequest(normalizedScan, completedQuantity, cleanNote);

        return api.completeTask(selectedTask.id(), request)
                .thenApply(updated -> {
                    replaceTask(updated);
                    return TaskActionOutcome.ok(updated, "Feladat #" + updated.id() + " sikeresen lezárva.");
                })
                .exceptionally(ex -> TaskActionOutcome.fail(formatError(ex, "A feladat lezárása sikertelen.")));
    }

    private void syncSelectionAfterReload() {
        if (tasks.isEmpty()) {
            selectedTask = null;
            return;
        }
        if (selectedTask != null) {
            for (TaskResponse item : tasks) {
                if (item.id() != null && item.id().equals(selectedTask.id())) {
                    selectedTask = item;
                    return;
                }
            }
        }
        selectedTask = tasks.get(0);
    }

    private void replaceTask(TaskResponse updated) {
        if (updated == null) {
            return;
        }
        selectedTask = updated;
        for (int i = 0; i < tasks.size(); i++) {
            if (tasks.get(i).id() != null && tasks.get(i).id().equals(updated.id())) {
                tasks.set(i, updated);
                return;
            }
        }
        tasks.add(updated);
    }

    private boolean isPresent(String value) {
        return value != null && !value.isBlank();
    }

    private int parsePositiveInt(String text) {
        if (!isPresent(text)) {
            return -1;
        }
        try {
            int value = Integer.parseInt(text.trim());
            return value > 0 ? value : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private String formatError(Throwable throwable, String fallback) {
        Throwable cause = (throwable instanceof CompletionException && throwable.getCause() != null)
                ? throwable.getCause()
                : throwable;

        if (cause instanceof ApiProblemException problem) {
            if (problem.getStatus() == 409) {
                return "Állapot hiba (409): " + problem.getDetail();
            }
            return problem.getDetail();
        }
        return fallback + " (Szerver nem érhető el.)";
    }
}

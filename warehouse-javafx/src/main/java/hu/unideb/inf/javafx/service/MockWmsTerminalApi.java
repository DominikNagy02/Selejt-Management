package hu.unideb.inf.javafx.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;

public class MockWmsTerminalApi implements WmsTerminalApi {

    private static final int MOCK_MAX_QUANTITY = 100;

    private final AtomicLong itemIdSeq = new AtomicLong(1000);
    private final Map<Long, TerminalTask> tasks = new LinkedHashMap<>();

    public MockWmsTerminalApi() {
        tasks.put(1L, new TerminalTask(
                1L, "PICKING", "PENDING", 1,
                "Ipari csavar M8", "BATCH-2026-A1",
                "S-04-12", 0, null, 0, 25
        ));
        tasks.put(2L, new TerminalTask(
                2L, "TRANSFER", "PENDING", 2,
                "Védőkesztyű L", "BATCH-2026-B4",
                "S-01-01", 1, "S-02-05", 0, 10
        ));
    }

    @Override
    public CompletableFuture<LoginResult> login(String username, String password) {
        if ("worker".equals(username) && "worker123".equals(password)) {
            return CompletableFuture.completedFuture(
                    new LoginResult("mock-jwt-worker-token", "worker", "WORKER")
            );
        }
        if ("admin".equals(username) && "admin123".equals(password)) {
            return CompletableFuture.completedFuture(
                    new LoginResult("mock-jwt-admin-token", "admin", "ADMIN")
            );
        }
        return CompletableFuture.failedFuture(new ApiProblemException(
                401,
                "Unauthorized",
                "Hibás felhasználónév vagy jelszó.",
                "https://smartwms.hu/errors/unauthorized",
                Map.of()
        ));
    }

    @Override
    public CompletableFuture<List<ShelfSuggestion>> suggestShelves(String productBarcode, int quantity) {
        if (productBarcode == null || productBarcode.isBlank() || quantity <= 0) {
            return CompletableFuture.completedFuture(List.of());
        }
        List<ShelfSuggestion> suggestions = List.of(
                new ShelfSuggestion(11L, "S-01-01", "NORMAL", new BigDecimal("180.000"), new BigDecimal("1.200000")),
                new ShelfSuggestion(12L, "S-01-02", "NORMAL", new BigDecimal("350.000"), new BigDecimal("2.500000")),
                new ShelfSuggestion(45L, "S-04-12", "NORMAL", new BigDecimal("500.000"), new BigDecimal("4.000000"))
        );
        return CompletableFuture.completedFuture(suggestions);
    }

    @Override
    public CompletableFuture<InboundResult> submitInbound(InboundRequest request) {
        if (request == null || request.quantity() <= 0) {
            return CompletableFuture.failedFuture(new ApiProblemException(
                    400,
                    "Bad Request",
                    "A mennyiségnek pozitívnak kell lennie.",
                    "https://smartwms.hu/errors/validation",
                    Map.of("quantity", "Pozitív egész szám szükséges")
            ));
        }
        if (request.quantity() > MOCK_MAX_QUANTITY) {
            return CompletableFuture.failedFuture(new ApiProblemException(
                    409,
                    "Shelf Capacity Exceeded",
                    "A kiválasztott polc teherbírása túllépésre kerülne (max. demó mennyiség: " + MOCK_MAX_QUANTITY + ").",
                    "https://smartwms.hu/errors/shelf-capacity-exceeded",
                    Map.of()
            ));
        }
        String shelfCode = "S-04-" + request.shelfId();
        BigDecimal addedWeight = BigDecimal.valueOf(request.quantity() * 2.5);
        BigDecimal addedVolume = BigDecimal.valueOf(request.quantity() * 0.02);
        return CompletableFuture.completedFuture(new InboundResult(
                itemIdSeq.incrementAndGet(),
                shelfCode,
                request.quantity(),
                addedWeight,
                addedVolume,
                "STORED"
        ));
    }

    @Override
    public CompletableFuture<List<TerminalTask>> fetchMyTasks() {
        List<TerminalTask> list = new ArrayList<>(tasks.values());
        list.sort(Comparator.comparingInt(TerminalTask::priority));
        return CompletableFuture.completedFuture(list);
    }

    @Override
    public CompletableFuture<TerminalTask> acceptTask(long taskId) {
        TerminalTask current = tasks.get(taskId);
        if (current == null) {
            return taskNotFound(taskId);
        }
        if (!"PENDING".equals(current.status())) {
            return invalidState("Csak PENDING állapotú feladat fogadható el.");
        }
        TerminalTask updated = withStatus(current, "IN_PROGRESS");
        tasks.put(taskId, updated);
        return CompletableFuture.completedFuture(updated);
    }

    @Override
    public CompletableFuture<TerminalTask> completeTask(long taskId) {
        TerminalTask current = tasks.get(taskId);
        if (current == null) {
            return taskNotFound(taskId);
        }
        if (!"IN_PROGRESS".equals(current.status())) {
            return invalidState("Csak IN_PROGRESS állapotú feladat zárható le.");
        }
        TerminalTask updated = withStatus(current, "COMPLETED");
        tasks.put(taskId, updated);
        return CompletableFuture.completedFuture(updated);
    }

    @Override
    public CompletableFuture<Void> submitTransfer(TransferRequest request) {
        if (request == null || request.quantity() <= 0) {
            return CompletableFuture.failedFuture(new ApiProblemException(
                    400, "Bad Request", "Érvénytelen áthelyezési kérés.", "about:blank", Map.of()
            ));
        }
        boolean sameLocation = request.sourceShelfCode() != null
                && request.sourceShelfCode().equalsIgnoreCase(request.targetShelfCode())
                && request.sourceTierLevel() == request.targetTierLevel();
        if (sameLocation) {
            return CompletableFuture.failedFuture(new ApiProblemException(
                    400, "Bad Request", "A forrás és a cél polc/szint nem egyezhet meg.", "about:blank", Map.of()
            ));
        }
        if (request.quantity() > MOCK_MAX_QUANTITY) {
            return CompletableFuture.failedFuture(new ApiProblemException(
                    409,
                    "Shelf Capacity Exceeded",
                    "A célpolc (" + request.targetShelfCode() + ") kapacitása nem elegendő.",
                    "https://smartwms.hu/errors/shelf-capacity-exceeded",
                    Map.of()
            ));
        }
        return CompletableFuture.completedFuture(null);
    }

    private TerminalTask withStatus(TerminalTask task, String newStatus) {
        return new TerminalTask(
                task.id(), task.taskType(), newStatus, task.priority(),
                task.productName(), task.lotNumber(),
                task.sourceShelfCode(), task.sourceTierLevel(),
                task.targetShelfCode(), task.targetTierLevel(),
                task.quantity()
        );
    }

    private CompletableFuture<TerminalTask> taskNotFound(long taskId) {
        return CompletableFuture.failedFuture(new ApiProblemException(
                404, "Not Found", "A feladat nem található: #" + taskId, "about:blank", Map.of()
        ));
    }

    private CompletableFuture<TerminalTask> invalidState(String detail) {
        return CompletableFuture.failedFuture(new ApiProblemException(
                409, "Invalid Task State", detail, "https://smartwms.hu/errors/invalid-task-state", Map.of()
        ));
    }
}
package hu.unideb.inf.javafx.service;

import hu.unideb.inf.core.dto.InboundRequest;
import hu.unideb.inf.core.dto.InboundResponse;
import hu.unideb.inf.core.dto.LoginResponse;
import hu.unideb.inf.core.dto.ProductResponse;
import hu.unideb.inf.core.dto.ShelfResponse;
import hu.unideb.inf.core.dto.ShelfSuggestionResponse;
import hu.unideb.inf.core.dto.TaskCompleteRequest;
import hu.unideb.inf.core.dto.TaskLineResponse;
import hu.unideb.inf.core.dto.TaskResponse;
import hu.unideb.inf.core.dto.TransferRequest;
import hu.unideb.inf.core.enums.InventoryStatus;
import hu.unideb.inf.core.enums.Role;
import hu.unideb.inf.core.enums.StorageType;
import hu.unideb.inf.core.enums.TaskStatus;
import hu.unideb.inf.core.enums.TaskType;
import hu.unideb.inf.core.enums.ZoneType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

public class MockWmsTerminalApi implements WmsTerminalApi {

    private static final int MOCK_MAX_QUANTITY = 100;

    private final AtomicLong itemIdSeq = new AtomicLong(1000);
    private final Map<String, ProductResponse> productsByBarcode = new ConcurrentHashMap<>();
    private final Map<Long, ProductResponse> productsById = new ConcurrentHashMap<>();
    private final Map<String, ShelfResponse> shelvesByCode = new ConcurrentHashMap<>();
    private final Map<Long, ShelfResponse> shelvesById = new ConcurrentHashMap<>();
    private final List<InboundResponse> inventoryItems = new CopyOnWriteArrayList<>();
    private final Map<Long, TaskResponse> tasks = new ConcurrentHashMap<>();

    public MockWmsTerminalApi() {
        Instant now = Instant.now();

        registerProduct(new ProductResponse(
                1L, "SKU-M8", "5991234567890", "Ipari csavar M8", "Horganyzott M8 csavar",
                new BigDecimal("2.500"), new BigDecimal("0.020000"),
                false, ZoneType.NORMAL, 20, true, now, now
        ));
        registerProduct(new ProductResponse(
                2L, "SKU-GLOVE", "5990000000002", "Védőkesztyű L", "Ipari munkavédelmi kesztyű",
                new BigDecimal("0.400"), new BigDecimal("0.005000"),
                false, ZoneType.NORMAL, 50, true, now, now
        ));

        registerShelf(new ShelfResponse(
                11L, 1L, "Z-NORM", "S-01-01", StorageType.RACK, 3,
                new BigDecimal("500.000"), new BigDecimal("4.000000"),
                new BigDecimal("320.000"), new BigDecimal("2.800000"), true, now, now
        ));
        registerShelf(new ShelfResponse(
                12L, 1L, "Z-NORM", "S-01-02", StorageType.RACK, 3,
                new BigDecimal("500.000"), new BigDecimal("4.000000"),
                new BigDecimal("150.000"), new BigDecimal("1.500000"), true, now, now
        ));
        registerShelf(new ShelfResponse(
                25L, 1L, "Z-NORM", "S-02-05", StorageType.RACK, 2,
                new BigDecimal("400.000"), new BigDecimal("3.000000"),
                new BigDecimal("80.000"), new BigDecimal("0.900000"), true, now, now
        ));
        registerShelf(new ShelfResponse(
                45L, 1L, "Z-NORM", "S-04-12", StorageType.RACK, 4,
                new BigDecimal("600.000"), new BigDecimal("5.000000"),
                new BigDecimal("100.000"), new BigDecimal("1.000000"), true, now, now
        ));

        inventoryItems.add(new InboundResponse(
                501L, 1L, "SKU-M8", "Ipari csavar M8",
                45L, "S-04-12", 0, "BATCH-2026-A1", LocalDate.of(2027, 12, 31),
                40, new BigDecimal("100.000"), new BigDecimal("1.000000"),
                InventoryStatus.STORED, now
        ));
        inventoryItems.add(new InboundResponse(
                502L, 2L, "SKU-GLOVE", "Védőkesztyű L",
                11L, "S-01-01", 1, "BATCH-2026-B4", null,
                30, new BigDecimal("320.000"), new BigDecimal("2.800000"),
                InventoryStatus.STORED, now
        ));

        tasks.put(1L, new TaskResponse(
                1L, TaskType.PICKING, TaskStatus.PENDING, 1,
                1L, "SKU-M8", 501L,
                45L, "S-04-12", 0,
                null, null, null,
                25, 100L, "DO-2026-001",
                2L, "worker", 1L, "admin",
                "Sürgős komissiózás",
                List.of(new TaskLineResponse(
                        10L, 501L, 1L, "BATCH-2026-A1",
                        45L, "S-04-12", 0,
                        null, null, null,
                        25, 0
                )),
                now, null, null, now
        ));
        tasks.put(2L, new TaskResponse(
                2L, TaskType.TRANSFER, TaskStatus.PENDING, 2,
                2L, "SKU-GLOVE", 502L,
                11L, "S-01-01", 1,
                25L, "S-02-05", 0,
                10, null, null,
                2L, "worker", 1L, "admin",
                "Polc átszervezés",
                List.of(),
                now, null, null, now
        ));
    }

    @Override
    public CompletableFuture<LoginResponse> login(String username, String password) {
        Instant expiresAt = Instant.now().plus(8, ChronoUnit.HOURS);
        if ("worker".equals(username) && "worker123".equals(password)) {
            return CompletableFuture.completedFuture(new LoginResponse(
                    "mock-jwt-worker-token", "Bearer", expiresAt,
                    2L, "worker", "Raktáros Demó", Role.WORKER
            ));
        }
        if ("admin".equals(username) && "admin123".equals(password)) {
            return CompletableFuture.completedFuture(new LoginResponse(
                    "mock-jwt-admin-token", "Bearer", expiresAt,
                    1L, "admin", "Adminisztrátor Demó", Role.ADMIN
            ));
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
    public CompletableFuture<ProductResponse> findProductByBarcode(String barcode) {
        ProductResponse product = barcode == null ? null : productsByBarcode.get(barcode.trim());
        if (product == null) {
            return CompletableFuture.failedFuture(new ApiProblemException(
                    404, "Not Found", "Termék nem található ezzel a vonalkóddal: " + barcode, "about:blank", Map.of()
            ));
        }
        return CompletableFuture.completedFuture(product);
    }

    @Override
    public CompletableFuture<ShelfResponse> findShelfByCode(String shelfCode) {
        ShelfResponse shelf = shelfCode == null
                ? null
                : shelvesByCode.get(shelfCode.trim().toUpperCase(Locale.ROOT));
        if (shelf == null) {
            return CompletableFuture.failedFuture(new ApiProblemException(
                    404, "Not Found", "Polc nem található ezzel a kóddal: " + shelfCode, "about:blank", Map.of()
            ));
        }
        return CompletableFuture.completedFuture(shelf);
    }

    @Override
    public CompletableFuture<List<InboundResponse>> fetchInventoryByShelf(long shelfId) {
        List<InboundResponse> matched = inventoryItems.stream()
                .filter(item -> item.shelfId() != null && item.shelfId() == shelfId)
                .toList();
        return CompletableFuture.completedFuture(matched);
    }

    @Override
    public CompletableFuture<List<ShelfSuggestionResponse>> suggestShelves(long productId, int quantity) {
        if (productId <= 0 || quantity <= 0) {
            return CompletableFuture.completedFuture(List.of());
        }
        List<ShelfSuggestionResponse> suggestions = List.of(
                new ShelfSuggestionResponse(11L, "S-01-01", ZoneType.NORMAL, new BigDecimal("180.000"), new BigDecimal("1.200000")),
                new ShelfSuggestionResponse(12L, "S-01-02", ZoneType.NORMAL, new BigDecimal("350.000"), new BigDecimal("2.500000")),
                new ShelfSuggestionResponse(45L, "S-04-12", ZoneType.NORMAL, new BigDecimal("500.000"), new BigDecimal("4.000000"))
        );
        return CompletableFuture.completedFuture(suggestions);
    }

    @Override
    public CompletableFuture<InboundResponse> submitInbound(InboundRequest request) {
        if (request == null || request.productId() == null || request.shelfId() == null || request.quantity() <= 0) {
            return CompletableFuture.failedFuture(new ApiProblemException(
                    400,
                    "Bad Request",
                    "Érvénytelen bevételezési kérés.",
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
        ProductResponse product = productsById.get(request.productId());
        ShelfResponse shelf = shelvesById.get(request.shelfId());
        String sku = product != null ? product.sku() : "SKU-" + request.productId();
        String productName = product != null ? product.name() : "Termék #" + request.productId();
        String shelfCode = shelf != null ? shelf.code() : "S-04-" + request.shelfId();
        int tier = request.tierLevel() != null ? request.tierLevel() : 0;

        InboundResponse created = new InboundResponse(
                itemIdSeq.incrementAndGet(),
                request.productId(),
                sku,
                productName,
                request.shelfId(),
                shelfCode,
                tier,
                request.batchNumber(),
                request.expirationDate(),
                request.quantity(),
                BigDecimal.valueOf(request.quantity() * 2.5),
                BigDecimal.valueOf(request.quantity() * 0.02),
                InventoryStatus.STORED,
                Instant.now()
        );
        inventoryItems.add(created);
        return CompletableFuture.completedFuture(created);
    }

    @Override
    public CompletableFuture<List<TaskResponse>> fetchMyTasks() {
        List<TaskResponse> list = new ArrayList<>(tasks.values());
        list.sort(Comparator.comparingInt(TaskResponse::priority));
        return CompletableFuture.completedFuture(list);
    }

    @Override
    public CompletableFuture<TaskResponse> acceptTask(long taskId) {
        TaskResponse current = tasks.get(taskId);
        if (current == null) {
            return taskNotFound(taskId);
        }
        if (current.status() != TaskStatus.PENDING) {
            return invalidState("Csak PENDING állapotú feladat fogadható el.");
        }
        Instant now = Instant.now();
        TaskResponse updated = copyWithStatus(current, TaskStatus.IN_PROGRESS, now, null, now);
        tasks.put(taskId, updated);
        return CompletableFuture.completedFuture(updated);
    }

    @Override
    public CompletableFuture<TaskResponse> completeTask(long taskId, TaskCompleteRequest request) {
        if (request == null || request.scannedShelfCode() == null
                || request.scannedShelfCode().isBlank() || request.completedQuantity() <= 0) {
            return CompletableFuture.failedFuture(new ApiProblemException(
                    400, "Bad Request", "Érvénytelen feladatlezárási adatok.", "about:blank", Map.of()
            ));
        }
        TaskResponse current = tasks.get(taskId);
        if (current == null) {
            return taskNotFound(taskId);
        }
        if (current.status() != TaskStatus.IN_PROGRESS) {
            return invalidState("Csak IN_PROGRESS állapotú feladat zárható le.");
        }
        Instant now = Instant.now();
        TaskResponse updated = copyWithStatus(current, TaskStatus.COMPLETED, current.startedAt(), now, now);
        tasks.put(taskId, updated);
        return CompletableFuture.completedFuture(updated);
    }

    @Override
    public CompletableFuture<InboundResponse> submitTransfer(TransferRequest request) {
        if (request == null || request.inventoryId() == null || request.fromShelfId() == null
                || request.toShelfId() == null || request.quantity() <= 0) {
            return CompletableFuture.failedFuture(new ApiProblemException(
                    400, "Bad Request", "Érvénytelen áthelyezési kérés.", "about:blank", Map.of()
            ));
        }
        boolean sameLocation = request.fromShelfId().equals(request.toShelfId())
                && request.fromTierLevel() == request.toTierLevel();
        if (sameLocation) {
            return CompletableFuture.failedFuture(new ApiProblemException(
                    400, "Bad Request", "A forrás és a cél polc/szint nem egyezhet meg.", "about:blank", Map.of()
            ));
        }
        if (request.quantity() > MOCK_MAX_QUANTITY) {
            return CompletableFuture.failedFuture(new ApiProblemException(
                    409,
                    "Shelf Capacity Exceeded",
                    "A célpolc kapacitása nem elegendő.",
                    "https://smartwms.hu/errors/shelf-capacity-exceeded",
                    Map.of()
            ));
        }
        ShelfResponse targetShelf = shelvesById.get(request.toShelfId());
        String targetCode = targetShelf != null ? targetShelf.code() : "S-" + request.toShelfId();
        return CompletableFuture.completedFuture(new InboundResponse(
                request.inventoryId(),
                1L, "SKU-M8", "Ipari csavar M8",
                request.toShelfId(), targetCode, request.toTierLevel(),
                "BATCH-TRANSFER", null, request.quantity(),
                BigDecimal.valueOf(request.quantity() * 2.5),
                BigDecimal.valueOf(request.quantity() * 0.02),
                InventoryStatus.STORED,
                Instant.now()
        ));
    }

    private void registerProduct(ProductResponse product) {
        productsByBarcode.put(product.barcode(), product);
        productsById.put(product.id(), product);
    }

    private void registerShelf(ShelfResponse shelf) {
        shelvesByCode.put(shelf.code().toUpperCase(Locale.ROOT), shelf);
        shelvesById.put(shelf.id(), shelf);
    }

    private TaskResponse copyWithStatus(
            TaskResponse task,
            TaskStatus newStatus,
            Instant startedAt,
            Instant completedAt,
            Instant updatedAt
    ) {
        return new TaskResponse(
                task.id(), task.taskType(), newStatus, task.priority(),
                task.productId(), task.productSku(), task.inventoryId(),
                task.fromShelfId(), task.fromShelfCode(), task.fromTierLevel(),
                task.toShelfId(), task.toShelfCode(), task.toTierLevel(),
                task.quantity(), task.deliveryOrderId(), task.doNumber(),
                task.assignedToId(), task.assignedToUsername(),
                task.createdById(), task.createdByUsername(),
                task.note(), task.lines(),
                task.createdAt(), startedAt, completedAt, updatedAt
        );
    }

    private CompletableFuture<TaskResponse> taskNotFound(long taskId) {
        return CompletableFuture.failedFuture(new ApiProblemException(
                404, "Not Found", "A feladat nem található: #" + taskId, "about:blank", Map.of()
        ));
    }

    private CompletableFuture<TaskResponse> invalidState(String detail) {
        return CompletableFuture.failedFuture(new ApiProblemException(
                409, "Invalid Task State", detail, "https://smartwms.hu/errors/invalid-task-state", Map.of()
        ));
    }
}

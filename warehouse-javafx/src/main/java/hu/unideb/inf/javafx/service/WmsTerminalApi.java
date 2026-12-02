package hu.unideb.inf.javafx.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public interface WmsTerminalApi {

    // --- Kliensoldali DTO rekordok (FX3–FX6 képernyőkhöz) ---

    record LoginResult(String jwtToken, String username, String role) {}

    record ShelfSuggestion(
            long shelfId,
            String shelfCode,
            String zoneType,
            BigDecimal remainingWeightKg,
            BigDecimal remainingVolumeM3
    ) {}

    record InboundRequest(
            String productBarcode,
            long shelfId,
            int tierLevel,
            String batchNumber,
            int quantity,
            LocalDate expirationDate
    ) {}

    record InboundResult(
            long inventoryItemId,
            String shelfCode,
            int quantity,
            BigDecimal currentShelfWeightKg,
            BigDecimal currentShelfVolumeM3,
            String status
    ) {}

    record TerminalTask(
            long id,
            String taskType,
            String status,
            int priority,
            String productName,
            String lotNumber,
            String sourceShelfCode,
            int sourceTierLevel,
            String targetShelfCode,
            int targetTierLevel,
            int quantity
    ) {}

    record TransferRequest(
            String sourceShelfCode,
            int sourceTierLevel,
            String targetShelfCode,
            int targetTierLevel,
            int quantity
    ) {}

    // --- Aszinkron API műveletek ---

    CompletableFuture<LoginResult> login(String username, String password);

    CompletableFuture<List<ShelfSuggestion>> suggestShelves(String productBarcode, int quantity);

    CompletableFuture<InboundResult> submitInbound(InboundRequest request);

    CompletableFuture<List<TerminalTask>> fetchMyTasks();

    CompletableFuture<TerminalTask> acceptTask(long taskId);

    CompletableFuture<TerminalTask> completeTask(long taskId);

    CompletableFuture<Void> submitTransfer(TransferRequest request);
}
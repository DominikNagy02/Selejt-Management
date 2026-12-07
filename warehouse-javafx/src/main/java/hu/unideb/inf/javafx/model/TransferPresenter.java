package hu.unideb.inf.javafx.model;

import hu.unideb.inf.core.dto.InboundResponse;
import hu.unideb.inf.core.dto.ShelfResponse;
import hu.unideb.inf.core.dto.TransferRequest;
import hu.unideb.inf.javafx.service.ApiProblemException;
import hu.unideb.inf.javafx.service.WmsTerminalApi;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

public class TransferPresenter {

    public record SourceShelfOutcome(
            boolean success,
            ShelfResponse shelf,
            List<InboundResponse> items,
            String message
    ) {
        public static SourceShelfOutcome ok(ShelfResponse shelf, List<InboundResponse> items) {
            String msg = items.isEmpty()
                    ? "Forráspolc betöltve (" + shelf.code() + "), de nincs rajta áthelyezhető készlet."
                    : "Forráspolc betöltve (" + shelf.code() + "): " + items.size() + " tétel található.";
            return new SourceShelfOutcome(true, shelf, items, msg);
        }

        public static SourceShelfOutcome fail(String message) {
            return new SourceShelfOutcome(false, null, List.of(), message);
        }
    }

    public record TargetShelfOutcome(boolean success, ShelfResponse shelf, String message) {
        public static TargetShelfOutcome ok(ShelfResponse shelf) {
            return new TargetShelfOutcome(true, shelf, "Célpolc betöltve: " + shelf.code());
        }

        public static TargetShelfOutcome fail(String message) {
            return new TargetShelfOutcome(false, null, message);
        }
    }

    public record TransferOutcome(boolean success, InboundResponse response, String message) {
        public static TransferOutcome ok(InboundResponse response) {
            return new TransferOutcome(
                    true,
                    response,
                    "Sikeres áthelyezés: " + response.quantity() + " db → "
                            + response.shelfCode() + " (L" + response.tierLevel() + ")"
            );
        }

        public static TransferOutcome fail(String message) {
            return new TransferOutcome(false, null, message);
        }
    }

    private WmsTerminalApi api;
    private ShelfResponse sourceShelf;
    private ShelfResponse targetShelf;
    private final List<InboundResponse> sourceItems = new ArrayList<>();
    private InboundResponse selectedItem;

    public TransferPresenter(WmsTerminalApi api) {
        this.api = api;
    }

    public void setApi(WmsTerminalApi api) {
        this.api = api;
    }

    public ShelfResponse getSourceShelf() {
        return sourceShelf;
    }

    public ShelfResponse getTargetShelf() {
        return targetShelf;
    }

    public List<InboundResponse> getSourceItems() {
        return Collections.unmodifiableList(sourceItems);
    }

    public InboundResponse getSelectedItem() {
        return selectedItem;
    }

    public void selectItem(InboundResponse item) {
        this.selectedItem = item;
    }

    public void clearAll() {
        this.sourceShelf = null;
        this.targetShelf = null;
        this.sourceItems.clear();
        this.selectedItem = null;
    }

    public CompletableFuture<SourceShelfOutcome> loadSourceShelf(String shelfCode) {
        if (!isPresent(shelfCode)) {
            return CompletableFuture.completedFuture(
                    SourceShelfOutcome.fail("A forráspolc kódjának megadása kötelező.")
            );
        }

        return api.findShelfByCode(shelfCode.trim())
                .thenCompose(shelf -> api.fetchInventoryByShelf(shelf.id())
                        .thenApply(items -> {
                            this.sourceShelf = shelf;
                            this.sourceItems.clear();
                            if (items != null) {
                                this.sourceItems.addAll(items);
                            }
                            this.selectedItem = this.sourceItems.isEmpty() ? null : this.sourceItems.get(0);
                            return SourceShelfOutcome.ok(shelf, List.copyOf(this.sourceItems));
                        }))
                .exceptionally(ex -> {
                    this.sourceShelf = null;
                    this.sourceItems.clear();
                    this.selectedItem = null;
                    return SourceShelfOutcome.fail(formatError(ex, "A forráspolc nem található."));
                });
    }

    public CompletableFuture<TargetShelfOutcome> loadTargetShelf(String shelfCode) {
        if (!isPresent(shelfCode)) {
            return CompletableFuture.completedFuture(
                    TargetShelfOutcome.fail("A célpolc kódjának megadása kötelező.")
            );
        }

        return api.findShelfByCode(shelfCode.trim())
                .thenApply(shelf -> {
                    this.targetShelf = shelf;
                    return TargetShelfOutcome.ok(shelf);
                })
                .exceptionally(ex -> {
                    this.targetShelf = null;
                    return TargetShelfOutcome.fail(formatError(ex, "A célpolc nem található."));
                });
    }

    public CompletableFuture<TransferOutcome> submitTransfer(
            String targetTierText,
            String quantityText,
            String reason
    ) {
        if (sourceShelf == null) {
            return CompletableFuture.completedFuture(
                    TransferOutcome.fail("Előbb tölts be egy forráspolcot.")
            );
        }
        if (selectedItem == null) {
            return CompletableFuture.completedFuture(
                    TransferOutcome.fail("Válassz ki egy áthelyezendő készlettételt a listából.")
            );
        }
        if (targetShelf == null) {
            return CompletableFuture.completedFuture(
                    TransferOutcome.fail("Előbb tölts be egy célpolcot.")
            );
        }

        int targetTier = parseNonNegativeInt(targetTierText);
        if (targetTier < 0) {
            return CompletableFuture.completedFuture(
                    TransferOutcome.fail("A cél polcszint 0 vagy pozitív egész szám lehet.")
            );
        }

        int quantity = parsePositiveInt(quantityText);
        if (quantity <= 0) {
            return CompletableFuture.completedFuture(
                    TransferOutcome.fail("A mennyiségnek pozitív egész számnak kell lennie.")
            );
        }
        if (selectedItem.quantity() > 0 && quantity > selectedItem.quantity()) {
            return CompletableFuture.completedFuture(
                    TransferOutcome.fail("A mennyiség nem haladhatja meg az elérhető készletet ("
                            + selectedItem.quantity() + " db).")
            );
        }

        int fromTier = selectedItem.tierLevel() != null ? selectedItem.tierLevel() : 0;
        if (sourceShelf.id() != null && sourceShelf.id().equals(targetShelf.id()) && fromTier == targetTier) {
            return CompletableFuture.completedFuture(
                    TransferOutcome.fail("A forrás és a cél polc/szint nem egyezhet meg.")
            );
        }

        String cleanReason = isPresent(reason) ? reason.trim() : null;
        TransferRequest request = new TransferRequest(
                selectedItem.inventoryItemId(),
                sourceShelf.id(),
                fromTier,
                targetShelf.id(),
                targetTier,
                quantity,
                cleanReason
        );

        return api.submitTransfer(request)
                .thenApply(TransferOutcome::ok)
                .exceptionally(ex -> TransferOutcome.fail(formatError(ex, "Az áthelyezés sikertelen.")));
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

    private int parseNonNegativeInt(String text) {
        if (!isPresent(text)) {
            return 0;
        }
        try {
            int value = Integer.parseInt(text.trim());
            return value >= 0 ? value : -1;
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
                return "Kapacitás / állapot hiba (409): " + problem.getDetail();
            }
            return problem.getDetail();
        }
        return fallback + " (Szerver nem érhető el.)";
    }
}
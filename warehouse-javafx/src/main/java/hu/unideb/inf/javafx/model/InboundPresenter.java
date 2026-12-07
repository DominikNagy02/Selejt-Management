package hu.unideb.inf.javafx.model;

import hu.unideb.inf.core.dto.InboundRequest;
import hu.unideb.inf.core.dto.InboundResponse;
import hu.unideb.inf.core.dto.ProductResponse;
import hu.unideb.inf.core.dto.ShelfSuggestionResponse;
import hu.unideb.inf.javafx.service.ApiProblemException;
import hu.unideb.inf.javafx.service.WmsTerminalApi;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

public class InboundPresenter {

    public record ProductLookupOutcome(boolean success, ProductResponse product, String message) {
        public static ProductLookupOutcome ok(ProductResponse product) {
            return new ProductLookupOutcome(true, product, "Termék betöltve: " + product.name());
        }

        public static ProductLookupOutcome fail(String message) {
            return new ProductLookupOutcome(false, null, message);
        }
    }

    public record SuggestionOutcome(boolean success, List<ShelfSuggestionResponse> suggestions, String message) {
        public static SuggestionOutcome ok(List<ShelfSuggestionResponse> suggestions) {
            String msg = suggestions.isEmpty()
                    ? "Nincs szabad ajánlott polc ehhez a mennyiséghez."
                    : suggestions.size() + " ajánlott polc található.";
            return new SuggestionOutcome(true, suggestions, msg);
        }

        public static SuggestionOutcome fail(String message) {
            return new SuggestionOutcome(false, List.of(), message);
        }
    }

    public record InboundOutcome(boolean success, InboundResponse response, String message) {
        public static InboundOutcome ok(InboundResponse response) {
            return new InboundOutcome(
                    true,
                    response,
                    "Sikeres bevételezés: " + response.quantity() + " db → " + response.shelfCode()
            );
        }

        public static InboundOutcome fail(String message) {
            return new InboundOutcome(false, null, message);
        }
    }

    private WmsTerminalApi api;
    private ProductResponse selectedProduct;

    public InboundPresenter(WmsTerminalApi api) {
        this.api = Objects.requireNonNull(api, "api must not be null");
    }

    public void setApi(WmsTerminalApi api) {
        this.api = Objects.requireNonNull(api, "api must not be null");
    }

    public ProductResponse getSelectedProduct() {
        return selectedProduct;
    }

    public void clearSelection() {
        this.selectedProduct = null;
    }

    public CompletableFuture<ProductLookupOutcome> lookupProduct(String barcode) {
        clearSelection();
        if (barcode == null || barcode.isBlank()) {
            return CompletableFuture.completedFuture(ProductLookupOutcome.fail("A vonalkód megadása kötelező."));
        }

        return api.findProductByBarcode(barcode.trim())
                .thenApply(product -> {
                    this.selectedProduct = product;
                    return ProductLookupOutcome.ok(product);
                })
                .exceptionally(ex -> {
                    clearSelection();
                    return ProductLookupOutcome.fail(formatError(ex, "A termék nem található."));
                });
    }

    public CompletableFuture<SuggestionOutcome> loadSuggestions(String quantityText) {
        if (selectedProduct == null) {
            return CompletableFuture.completedFuture(SuggestionOutcome.fail("Előbb olvass be egy terméket."));
        }
        int quantity = parsePositiveInt(quantityText);
        if (quantity <= 0) {
            return CompletableFuture.completedFuture(SuggestionOutcome.fail("A mennyiségnek pozitív egész számnak kell lennie."));
        }

        return api.suggestShelves(selectedProduct.id(), quantity)
                .thenApply(SuggestionOutcome::ok)
                .exceptionally(ex -> SuggestionOutcome.fail(formatError(ex, "Nem sikerült polcajánlást lekérni.")));
    }

    public CompletableFuture<InboundOutcome> submitInbound(
            ShelfSuggestionResponse selectedShelf,
            String tierText,
            String batchNumber,
            LocalDate expirationDate,
            String quantityText
    ) {
        if (selectedProduct == null) {
            return CompletableFuture.completedFuture(InboundOutcome.fail("Nincs kiválasztott termék."));
        }
        if (selectedShelf == null) {
            return CompletableFuture.completedFuture(InboundOutcome.fail("Válassz ki egy célpolcot a listából."));
        }
        int quantity = parsePositiveInt(quantityText);
        if (quantity <= 0) {
            return CompletableFuture.completedFuture(InboundOutcome.fail("Érvénytelen mennyiség (pozitív szám szükséges)."));
        }
        int tierLevel = parseNonNegativeInt(tierText);
        if (tierLevel < 0) {
            return CompletableFuture.completedFuture(InboundOutcome.fail("A polcszint 0 vagy pozitív egész szám lehet."));
        }
        if (batchNumber == null || batchNumber.isBlank()) {
            return CompletableFuture.completedFuture(InboundOutcome.fail("A sarzsszám (batch) megadása kötelező."));
        }
        if (selectedProduct.requiresExpiry() && expirationDate == null) {
            return CompletableFuture.completedFuture(InboundOutcome.fail("Ehhez a termékhez kötelező a lejárati dátum."));
        }

        InboundRequest request = new InboundRequest(
                selectedProduct.id(),
                selectedShelf.shelfId(),
                tierLevel,
                batchNumber.trim(),
                expirationDate,
                quantity
        );

        return api.submitInbound(request)
                .thenApply(InboundOutcome::ok)
                .exceptionally(ex -> InboundOutcome.fail(formatError(ex, "A bevételezés sikertelen.")));
    }

    private int parsePositiveInt(String text) {
        if (text == null || text.isBlank()) {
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
        if (text == null || text.isBlank()) {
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
                return formatConflictPrefix(problem.getType()) + problem.getDetail();
            }
            return problem.getDetail();
        }
        return fallback + " (Szerver nem érhető el.)";
    }

    private String formatConflictPrefix(String type) {
        if (type != null) {
            if (type.contains("shelf-capacity-exceeded")) {
                return "Kapacitás hiba (409): ";
            }
            if (type.contains("zone-mismatch")) {
                return "Zóna hiba (409): ";
            }
        }
        return "Ütközés (409): ";
    }
}

package hu.unideb.inf.javafx.model;

import hu.unideb.inf.core.dto.InboundRequest;
import hu.unideb.inf.core.dto.InboundResponse;
import hu.unideb.inf.core.dto.ProductResponse;
import hu.unideb.inf.core.dto.ShelfSuggestionResponse;
import hu.unideb.inf.core.enums.InventoryStatus;
import hu.unideb.inf.core.enums.ZoneType;
import hu.unideb.inf.javafx.service.ApiProblemException;
import hu.unideb.inf.javafx.service.MockWmsTerminalApi;
import hu.unideb.inf.javafx.service.WmsTerminalApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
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
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InboundPresenterTest {

    @Mock
    private WmsTerminalApi mockApi;

    private InboundPresenter presenter;
    private ShelfSuggestionResponse sampleShelf;

    @BeforeEach
    void setUp() {
        presenter = new InboundPresenter(new MockWmsTerminalApi());
        sampleShelf = new ShelfSuggestionResponse(
                45L, "S-04-12", ZoneType.NORMAL,
                new BigDecimal("500.000"), new BigDecimal("4.000000")
        );
    }

    @Test
    void rejectsNullApiInConstructorAndSetter() {
        assertThrows(NullPointerException.class, () -> new InboundPresenter(null));
        assertThrows(NullPointerException.class, () -> presenter.setApi(null));
    }

    @Test
    void lookupProductValidatesInputLoadsProductAndClearsStaleSelectionOnFailure() {
        assertFalse(presenter.lookupProduct(null).join().success());
        assertFalse(presenter.lookupProduct("   ").join().success());
        assertNull(presenter.getSelectedProduct());

        var notFound = presenter.lookupProduct("000000").join();
        assertFalse(notFound.success());
        assertNull(notFound.product());

        var found = presenter.lookupProduct("  5991234567890  ").join();
        assertTrue(found.success());
        assertNotNull(found.product());
        assertEquals(1L, presenter.getSelectedProduct().id());

        // Subsequent failed lookup must clear the previously selected product
        var failedAfterSuccess = presenter.lookupProduct("9999999999999").join();
        assertFalse(failedAfterSuccess.success());
        assertNull(presenter.getSelectedProduct());

        // Subsequent blank lookup must also clear the previously selected product
        assertTrue(presenter.lookupProduct("5991234567890").join().success());
        assertNotNull(presenter.getSelectedProduct());
        assertFalse(presenter.lookupProduct("   ").join().success());
        assertNull(presenter.getSelectedProduct());

        assertTrue(presenter.lookupProduct("5991234567890").join().success());
        presenter.clearSelection();
        assertNull(presenter.getSelectedProduct());
    }

    @Test
    void loadSuggestionsValidatesSelectionQuantityAndHandlesEmptyList() {
        assertFalse(presenter.loadSuggestions("10").join().success());

        presenter.lookupProduct("5991234567890").join();
        assertFalse(presenter.loadSuggestions(null).join().success());
        assertFalse(presenter.loadSuggestions(" ").join().success());
        assertFalse(presenter.loadSuggestions("0").join().success());
        assertFalse(presenter.loadSuggestions("-5").join().success());
        assertFalse(presenter.loadSuggestions("abc").join().success());

        var ok = presenter.loadSuggestions("20").join();
        assertTrue(ok.success());
        assertEquals(3, ok.suggestions().size());
        assertTrue(ok.message().contains("3"));

        presenter.setApi(mockApi);
        when(mockApi.suggestShelves(anyLong(), anyInt()))
                .thenReturn(CompletableFuture.completedFuture(List.of()));

        var empty = presenter.loadSuggestions("20").join();
        assertTrue(empty.success());
        assertTrue(empty.suggestions().isEmpty());
        assertTrue(empty.message().contains("Nincs szabad"));
    }

    @Test
    void submitInboundValidatesFieldsAndHandlesSuccessAnd409Conflict() {
        assertFalse(presenter.submitInbound(sampleShelf, "0", "B1", null, "10").join().success());

        presenter.lookupProduct("5991234567890").join();

        assertFalse(presenter.submitInbound(null, "0", "B1", null, "10").join().success());
        assertFalse(presenter.submitInbound(sampleShelf, "0", "B1", null, "0").join().success());
        assertFalse(presenter.submitInbound(sampleShelf, "-1", "B1", null, "10").join().success());
        assertFalse(presenter.submitInbound(sampleShelf, "xyz", "B1", null, "10").join().success());
        assertFalse(presenter.submitInbound(sampleShelf, "0", null, null, "10").join().success());
        assertFalse(presenter.submitInbound(sampleShelf, "0", "   ", null, "10").join().success());

        // Blank tier defaults to 0
        var created = presenter.submitInbound(sampleShelf, "", "BATCH-2026-01", null, "20").join();
        assertTrue(created.success());
        assertNotNull(created.response());
        assertEquals(0, created.response().tierLevel());
        assertEquals(20, created.response().quantity());

        // 409 capacity conflict from MockWmsTerminalApi (>100 units)
        var conflict = presenter.submitInbound(sampleShelf, "1", "BATCH-BIG", null, "150").join();
        assertFalse(conflict.success());
        assertTrue(conflict.message().startsWith("Kapacitás hiba (409): "));
    }

    @Test
    void formatErrorDistinguishes409ConflictTypes() {
        Instant now = Instant.now();
        ProductResponse product = new ProductResponse(
                1L, "SKU-1", "599", "Teszt", "", BigDecimal.ONE, BigDecimal.ONE,
                false, ZoneType.CHILLED, 1, true, now, now
        );
        presenter.setApi(mockApi);
        when(mockApi.findProductByBarcode("599"))
                .thenReturn(CompletableFuture.completedFuture(product));
        presenter.lookupProduct("599").join();

        when(mockApi.submitInbound(any(InboundRequest.class)))
                .thenReturn(CompletableFuture.failedFuture(new ApiProblemException(
                        409, "Zone Type Mismatch", "Hűtött zóna szükséges.",
                        "https://smartwms.hu/errors/zone-mismatch", Map.of()
                )));
        var zoneErr = presenter.submitInbound(sampleShelf, "0", "B1", null, "10").join();
        assertFalse(zoneErr.success());
        assertEquals("Zóna hiba (409): Hűtött zóna szükséges.", zoneErr.message());

        when(mockApi.submitInbound(any(InboundRequest.class)))
                .thenReturn(CompletableFuture.failedFuture(new ApiProblemException(
                        409, "Optimistic Lock Conflict", "Az erőforrás módosult.",
                        "https://smartwms.hu/errors/optimistic-lock-conflict", Map.of()
                )));
        var genericConflict = presenter.submitInbound(sampleShelf, "0", "B1", null, "10").join();
        assertFalse(genericConflict.success());
        assertEquals("Ütközés (409): Az erőforrás módosult.", genericConflict.message());

        when(mockApi.submitInbound(any(InboundRequest.class)))
                .thenReturn(CompletableFuture.failedFuture(new ApiProblemException(
                        409, "Conflict", "Ismeretlen ütközés.", null, Map.of()
                )));
        var nullTypeConflict = presenter.submitInbound(sampleShelf, "0", "B1", null, "10").join();
        assertFalse(nullTypeConflict.success());
        assertEquals("Ütközés (409): Ismeretlen ütközés.", nullTypeConflict.message());
    }

    @Test
    void requiresExpiryProductEnforcesExpirationDate() {
        Instant now = Instant.now();
        ProductResponse chilledProduct = new ProductResponse(
                9L, "SKU-MILK", "5999999999999", "Tej 1L", "Hűtött áru",
                new BigDecimal("1.000"), new BigDecimal("0.001000"),
                true, ZoneType.CHILLED, 10, true, now, now
        );
        InboundResponse response = new InboundResponse(
                777L, 9L, "SKU-MILK", "Tej 1L",
                45L, "S-04-12", 0, "LOT-1", LocalDate.of(2027, 6, 1),
                12, new BigDecimal("12.000"), new BigDecimal("0.012000"),
                InventoryStatus.STORED, now
        );

        presenter.setApi(mockApi);
        when(mockApi.findProductByBarcode("5999999999999"))
                .thenReturn(CompletableFuture.completedFuture(chilledProduct));
        when(mockApi.submitInbound(any(InboundRequest.class)))
                .thenReturn(CompletableFuture.completedFuture(response));

        assertTrue(presenter.lookupProduct("5999999999999").join().success());

        var missingExpiry = presenter.submitInbound(sampleShelf, "0", "LOT-1", null, "12").join();
        assertFalse(missingExpiry.success());
        assertTrue(missingExpiry.message().contains("lejárati dátum"));

        var valid = presenter.submitInbound(sampleShelf, "0", "LOT-1", LocalDate.of(2027, 6, 1), "12").join();
        assertTrue(valid.success());
        assertEquals(777L, valid.response().inventoryItemId());
    }

    @Test
    void handlesNetworkAndGenericApiErrorsAcrossAllOperations() {
        presenter.setApi(mockApi);
        when(mockApi.findProductByBarcode(anyString()))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("Connection refused")));

        var lookupErr = presenter.lookupProduct("5991234567890").join();
        assertFalse(lookupErr.success());
        assertTrue(lookupErr.message().contains("Szerver nem érhető el"));

        Instant now = Instant.now();
        ProductResponse product = new ProductResponse(
                1L, "SKU-1", "599", "Teszt", "", BigDecimal.ONE, BigDecimal.ONE,
                false, ZoneType.NORMAL, 1, true, now, now
        );
        when(mockApi.findProductByBarcode("599"))
                .thenReturn(CompletableFuture.completedFuture(product));
        presenter.lookupProduct("599").join();

        when(mockApi.suggestShelves(anyLong(), anyInt()))
                .thenReturn(CompletableFuture.failedFuture(new ApiProblemException(
                        503, "Service Unavailable", "Ideiglenes hiba", "about:blank", Map.of()
                )));
        var suggestErr = presenter.loadSuggestions("10").join();
        assertFalse(suggestErr.success());
        assertEquals("Ideiglenes hiba", suggestErr.message());

        when(mockApi.submitInbound(any(InboundRequest.class)))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("Timeout")));
        var submitErr = presenter.submitInbound(sampleShelf, "0", "B1", null, "10").join();
        assertFalse(submitErr.success());
        assertTrue(submitErr.message().contains("Szerver nem érhető el"));
    }
}

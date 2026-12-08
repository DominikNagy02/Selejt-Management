package hu.unideb.inf.javafx.model;

import hu.unideb.inf.core.dto.InboundResponse;
import hu.unideb.inf.core.dto.ShelfResponse;
import hu.unideb.inf.core.dto.TransferRequest;
import hu.unideb.inf.core.enums.InventoryStatus;
import hu.unideb.inf.core.enums.StorageType;
import hu.unideb.inf.javafx.service.ApiProblemException;
import hu.unideb.inf.javafx.service.MockWmsTerminalApi;
import hu.unideb.inf.javafx.service.WmsTerminalApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransferPresenterTest {

    @Mock
    private WmsTerminalApi mockApi;

    private TransferPresenter presenter;

    @BeforeEach
    void setUp() {
        presenter = new TransferPresenter(new MockWmsTerminalApi());
    }

    @Test
    void rejectsNullApiInConstructorAndSetter() {
        assertThrows(NullPointerException.class, () -> new TransferPresenter(null));
        assertThrows(NullPointerException.class, () -> presenter.setApi(null));
    }

    @Test
    void loadSourceShelfHandlesValidationPopulatedEmptyAndNotFound() {
        assertFalse(presenter.loadSourceShelf(null).join().success());
        assertFalse(presenter.loadSourceShelf("   ").join().success());

        // Shelf with active inventory
        var loaded = presenter.loadSourceShelf("  s-04-12  ").join();
        assertTrue(loaded.success());
        assertNotNull(loaded.shelf());
        assertEquals(45L, presenter.getSourceShelf().id());
        assertEquals(1, presenter.getSourceItems().size());
        assertNotNull(presenter.getSelectedItem());
        assertEquals(501L, presenter.getSelectedItem().inventoryItemId());

        // Empty shelf (S-01-02 has no stock in MockWmsTerminalApi)
        var empty = presenter.loadSourceShelf("S-01-02").join();
        assertTrue(empty.success());
        assertTrue(empty.items().isEmpty());
        assertTrue(empty.message().contains("nincs rajta áthelyezhető készlet"));
        assertNull(presenter.getSelectedItem());

        // Unknown shelf clears previous state
        var notFound = presenter.loadSourceShelf("S-99-99").join();
        assertFalse(notFound.success());
        assertNull(presenter.getSourceShelf());
        assertTrue(presenter.getSourceItems().isEmpty());
        assertNull(presenter.getSelectedItem());
    }

    @Test
    void loadSourceShelfFiltersOutDepletedBlockedAndZeroQuantityItems() {
        presenter.setApi(mockApi);
        Instant now = Instant.now();

        ShelfResponse source = new ShelfResponse(
                11L, 1L, "Z-1", "S-01-01", StorageType.RACK, 3,
                BigDecimal.valueOf(500), BigDecimal.valueOf(4),
                BigDecimal.valueOf(100), BigDecimal.valueOf(1), true, now, now
        );
        InboundResponse storedOk = new InboundResponse(
                1L, 1L, "SKU-1", "Termék 1", 11L, "S-01-01", 0, "B-1", null, 15,
                BigDecimal.TEN, BigDecimal.ONE, InventoryStatus.STORED, now
        );
        InboundResponse depleted = new InboundResponse(
                2L, 1L, "SKU-1", "Termék 1", 11L, "S-01-01", 0, "B-2", null, 0,
                BigDecimal.ZERO, BigDecimal.ZERO, InventoryStatus.DEPLETED, now
        );
        InboundResponse blocked = new InboundResponse(
                3L, 1L, "SKU-1", "Termék 1", 11L, "S-01-01", 1, "B-3", null, 10,
                BigDecimal.TEN, BigDecimal.ONE, InventoryStatus.BLOCKED, now
        );
        InboundResponse zeroStored = new InboundResponse(
                4L, 1L, "SKU-1", "Termék 1", 11L, "S-01-01", 1, "B-4", null, 0,
                BigDecimal.ZERO, BigDecimal.ZERO, InventoryStatus.STORED, now
        );

        when(mockApi.findShelfByCode("S-01-01")).thenReturn(CompletableFuture.completedFuture(source));
        when(mockApi.fetchInventoryByShelf(11L)).thenReturn(
                CompletableFuture.completedFuture(Arrays.asList(null, depleted, blocked, zeroStored, storedOk))
        );

        var outcome = presenter.loadSourceShelf("S-01-01").join();
        assertTrue(outcome.success());
        assertEquals(1, outcome.items().size());
        assertEquals(1L, outcome.items().get(0).inventoryItemId());
        assertEquals(1L, presenter.getSelectedItem().inventoryItemId());

        // Defense-in-depth: even if a non-transferable item is manually selected, submitTransfer rejects it
        presenter.selectItem(blocked);
        assertFalse(presenter.submitTransfer("0", "5", null).join().success());

        presenter.selectItem(depleted);
        assertFalse(presenter.submitTransfer("0", "5", null).join().success());
    }

    @Test
    void loadTargetShelfAndClearAllManageState() {
        assertFalse(presenter.loadTargetShelf(null).join().success());
        assertFalse(presenter.loadTargetShelf(" ").join().success());

        var target = presenter.loadTargetShelf("s-02-05").join();
        assertTrue(target.success());
        assertEquals(25L, presenter.getTargetShelf().id());

        var missing = presenter.loadTargetShelf("S-99-99").join();
        assertFalse(missing.success());
        assertNull(presenter.getTargetShelf());

        presenter.loadSourceShelf("S-04-12").join();
        presenter.loadTargetShelf("S-02-05").join();
        presenter.clearAll();

        assertNull(presenter.getSourceShelf());
        assertNull(presenter.getTargetShelf());
        assertTrue(presenter.getSourceItems().isEmpty());
        assertNull(presenter.getSelectedItem());
    }

    @Test
    void submitTransferValidatesPreconditionsTierBoundsReasonLengthAndSucceeds() {
        // Missing source shelf
        assertFalse(presenter.submitTransfer("0", "10", null).join().success());

        // Empty source shelf -> no selected item
        presenter.loadSourceShelf("S-01-02").join();
        assertFalse(presenter.submitTransfer("0", "10", null).join().success());

        // Source loaded, missing target shelf
        presenter.loadSourceShelf("S-04-12").join();
        assertFalse(presenter.submitTransfer("0", "10", null).join().success());

        // Same shelf + same tier rejected
        presenter.loadTargetShelf("S-04-12").join();
        var sameLocation = presenter.submitTransfer("0", "10", "Teszt").join();
        assertFalse(sameLocation.success());
        assertTrue(sameLocation.message().contains("nem egyezhet meg"));

        // Same shelf with a different valid tier is allowed (S-04-12 has maxTiers=4)
        var sameShelfOtherTier = presenter.submitTransfer("1", "10", "Másik szint").join();
        assertTrue(sameShelfOtherTier.success());

        // Another target shelf validation errors (S-02-05 has maxTiers=2, valid tiers: 0, 1)
        presenter.loadTargetShelf("S-02-05").join();
        assertFalse(presenter.submitTransfer("-1", "10", null).join().success());
        assertFalse(presenter.submitTransfer("abc", "10", null).join().success());

        // Target tier >= maxTiers rejected
        var tierEqualMax = presenter.submitTransfer("2", "10", null).join();
        assertFalse(tierEqualMax.success());
        assertTrue(tierEqualMax.message().contains("legfeljebb 1"));

        var tierAboveMax = presenter.submitTransfer("5", "10", null).join();
        assertFalse(tierAboveMax.success());

        assertFalse(presenter.submitTransfer("0", null, null).join().success());
        assertFalse(presenter.submitTransfer("0", "0", null).join().success());
        assertFalse(presenter.submitTransfer("0", "-5", null).join().success());
        assertFalse(presenter.submitTransfer("0", "xyz", null).join().success());

        // Exceeds available stock (> 40 units)
        var overStock = presenter.submitTransfer("0", "50", null).join();
        assertFalse(overStock.success());
        assertTrue(overStock.message().contains("40 db"));

        // Reason exceeding 500 characters rejected
        String tooLongReason = "a".repeat(501);
        var reasonTooLong = presenter.submitTransfer("0", "10", tooLongReason).join();
        assertFalse(reasonTooLong.success());
        assertTrue(reasonTooLong.message().contains("500"));

        // Reason of exactly 500 characters succeeds
        String maxLengthReason = "a".repeat(500);
        assertTrue(presenter.submitTransfer("1", "10", maxLengthReason).join().success());

        // Successful transfer with blank tier -> defaults to 0
        var ok = presenter.submitTransfer("", "15", "  Átrendezés  ").join();
        assertTrue(ok.success());
        assertNotNull(ok.response());
        assertEquals("S-02-05", ok.response().shelfCode());
        assertEquals(0, ok.response().tierLevel());
        assertEquals(15, ok.response().quantity());

        // Manually setting selected item to null
        presenter.selectItem(null);
        assertFalse(presenter.submitTransfer("0", "5", null).join().success());
    }

    @Test
    void handlesRequestNormalizationApiConflictsAndNetworkErrors() {
        presenter.setApi(mockApi);
        Instant now = Instant.now();

        ShelfResponse source = new ShelfResponse(
                11L, 1L, "Z-1", "S-01-01", StorageType.RACK, 3,
                BigDecimal.valueOf(500), BigDecimal.valueOf(4),
                BigDecimal.valueOf(100), BigDecimal.valueOf(1), true, now, now
        );
        ShelfResponse target = new ShelfResponse(
                25L, 1L, "Z-1", "S-02-05", StorageType.RACK, 3,
                BigDecimal.valueOf(400), BigDecimal.valueOf(3),
                BigDecimal.valueOf(50), BigDecimal.valueOf(0.5), true, now, now
        );
        InboundResponse item = new InboundResponse(
                502L, 2L, "SKU-GLOVE", "Védőkesztyű L",
                11L, "S-01-01", null, "B-1", null, 30,
                BigDecimal.TEN, BigDecimal.ONE, InventoryStatus.STORED, now
        );
        InboundResponse moved = new InboundResponse(
                502L, 2L, "SKU-GLOVE", "Védőkesztyű L",
                25L, "S-02-05", 2, "B-1", null, 10,
                BigDecimal.TEN, BigDecimal.ONE, InventoryStatus.STORED, now
        );

        // Network error when loading source shelf
        when(mockApi.findShelfByCode("ERR"))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("Connection refused")));
        var netErr = presenter.loadSourceShelf("ERR").join();
        assertFalse(netErr.success());
        assertTrue(netErr.message().contains("Szerver nem érhető el"));

        // Successful loads + blank reason -> null + null fromTier -> 0 fallback
        when(mockApi.findShelfByCode("S-01-01")).thenReturn(CompletableFuture.completedFuture(source));
        when(mockApi.fetchInventoryByShelf(11L)).thenReturn(CompletableFuture.completedFuture(List.of(item)));
        when(mockApi.findShelfByCode("S-02-05")).thenReturn(CompletableFuture.completedFuture(target));
        when(mockApi.submitTransfer(any(TransferRequest.class)))
                .thenReturn(CompletableFuture.completedFuture(moved));

        assertTrue(presenter.loadSourceShelf("S-01-01").join().success());
        assertTrue(presenter.loadTargetShelf("S-02-05").join().success());
        assertTrue(presenter.submitTransfer("2", "10", "   ").join().success());

        ArgumentCaptor<TransferRequest> captor = ArgumentCaptor.forClass(TransferRequest.class);
        verify(mockApi).submitTransfer(captor.capture());
        assertEquals(502L, captor.getValue().inventoryId());
        assertEquals(11L, captor.getValue().fromShelfId());
        assertEquals(0, captor.getValue().fromTierLevel());
        assertEquals(25L, captor.getValue().toShelfId());
        assertEquals(2, captor.getValue().toTierLevel());
        assertEquals(10, captor.getValue().quantity());
        assertNull(captor.getValue().reason());

        // 409 conflict
        when(mockApi.submitTransfer(any(TransferRequest.class)))
                .thenReturn(CompletableFuture.failedFuture(new ApiProblemException(
                        409, "Shelf Capacity Exceeded", "A célpolc megtelt.", "about:blank", Map.of()
                )));
        var conflict = presenter.submitTransfer("2", "10", "Teszt").join();
        assertFalse(conflict.success());
        assertTrue(conflict.message().contains("409"));

        // Non-409 503 API error
        when(mockApi.fetchInventoryByShelf(anyLong()))
                .thenReturn(CompletableFuture.failedFuture(new ApiProblemException(
                        503, "Service Unavailable", "Karbantartás", "about:blank", Map.of()
                )));
        var apiErr = presenter.loadSourceShelf("S-01-01").join();
        assertFalse(apiErr.success());
        assertEquals("Karbantartás", apiErr.message());

        // Target shelf network error
        when(mockApi.findShelfByCode(anyString()))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("Timeout")));
        var targetErr = presenter.loadTargetShelf("S-02-05").join();
        assertFalse(targetErr.success());
        assertTrue(targetErr.message().contains("Szerver nem érhető el"));
    }
}

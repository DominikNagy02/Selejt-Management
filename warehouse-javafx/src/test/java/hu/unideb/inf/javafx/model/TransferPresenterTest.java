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
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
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
    void loadSourceShelfHandlesValidationPopulatedEmptyAndNotFound() {
        assertFalse(presenter.loadSourceShelf(null).join().success());
        assertFalse(presenter.loadSourceShelf("   ").join().success());

        // Készlettel rendelkező polc
        var loaded = presenter.loadSourceShelf("  s-04-12  ").join();
        assertTrue(loaded.success());
        assertNotNull(loaded.shelf());
        assertEquals(45L, presenter.getSourceShelf().id());
        assertEquals(1, presenter.getSourceItems().size());
        assertNotNull(presenter.getSelectedItem());
        assertEquals(501L, presenter.getSelectedItem().inventoryItemId());

        // Üres polc (S-01-02-n nincs készlet a MockWmsTerminalApi-ban)
        var empty = presenter.loadSourceShelf("S-01-02").join();
        assertTrue(empty.success());
        assertTrue(empty.items().isEmpty());
        assertTrue(empty.message().contains("nincs rajta áthelyezhető készlet"));
        assertNull(presenter.getSelectedItem());

        // Nem létező polc törli az előző állapotot
        var notFound = presenter.loadSourceShelf("S-99-99").join();
        assertFalse(notFound.success());
        assertNull(presenter.getSourceShelf());
        assertTrue(presenter.getSourceItems().isEmpty());
        assertNull(presenter.getSelectedItem());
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
    void submitTransferValidatesPreconditionsAndSucceeds() {
        // Hiányzó forráspolc
        assertFalse(presenter.submitTransfer("0", "10", null).join().success());

        // Üres forráspolc -> nincs kiválasztott tétel
        presenter.loadSourceShelf("S-01-02").join();
        assertFalse(presenter.submitTransfer("0", "10", null).join().success());

        // Betöltött forráspolc, de nincs célpolc
        presenter.loadSourceShelf("S-04-12").join();
        assertFalse(presenter.submitTransfer("0", "10", null).join().success());

        // Célpolc betöltése (azonos polc + azonos szint tiltása)
        presenter.loadTargetShelf("S-04-12").join();
        var sameLocation = presenter.submitTransfer("0", "10", "Teszt").join();
        assertFalse(sameLocation.success());
        assertTrue(sameLocation.message().contains("nem egyezhet meg"));

        // Ugyanazon a polcon másik szintre engedélyezett
        var sameShelfOtherTier = presenter.submitTransfer("1", "10", "Másik szint").join();
        assertTrue(sameShelfOtherTier.success());

        // Másik célpolc validációs hibái
        presenter.loadTargetShelf("S-02-05").join();
        assertFalse(presenter.submitTransfer("-1", "10", null).join().success());
        assertFalse(presenter.submitTransfer("abc", "10", null).join().success());
        assertFalse(presenter.submitTransfer("0", null, null).join().success());
        assertFalse(presenter.submitTransfer("0", "0", null).join().success());
        assertFalse(presenter.submitTransfer("0", "-5", null).join().success());
        assertFalse(presenter.submitTransfer("0", "xyz", null).join().success());

        // Elérhető készlet túllépése (40 db felett)
        var overStock = presenter.submitTransfer("0", "50", null).join();
        assertFalse(overStock.success());
        assertTrue(overStock.message().contains("40 db"));

        // Sikeres áthelyezés üres tier -> 0 alapértékkel
        var ok = presenter.submitTransfer("", "15", "  Átrendezés  ").join();
        assertTrue(ok.success());
        assertNotNull(ok.response());
        assertEquals("S-02-05", ok.response().shelfCode());
        assertEquals(0, ok.response().tierLevel());
        assertEquals(15, ok.response().quantity());

        // Kézi selectItem null-ra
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
                25L, 1L, "Z-1", "S-02-05", StorageType.RACK, 2,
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

        // Hálózati hiba forráspolc betöltésnél
        when(mockApi.findShelfByCode("ERR"))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("Connection refused")));
        var netErr = presenter.loadSourceShelf("ERR").join();
        assertFalse(netErr.success());
        assertTrue(netErr.message().contains("Szerver nem érhető el"));

        // Sikeres betöltések + üres reason -> null ellenőrzés + null fromTier -> 0 fallback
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

        // 409 konfliktus
        when(mockApi.submitTransfer(any(TransferRequest.class)))
                .thenReturn(CompletableFuture.failedFuture(new ApiProblemException(
                        409, "Shelf Capacity Exceeded", "A célpolc megtelt.", "about:blank", Map.of()
                )));
        var conflict = presenter.submitTransfer("2", "10", "Teszt").join();
        assertFalse(conflict.success());
        assertTrue(conflict.message().contains("409"));

        // Egyéb 503 API hiba
        when(mockApi.fetchInventoryByShelf(anyLong()))
                .thenReturn(CompletableFuture.failedFuture(new ApiProblemException(
                        503, "Service Unavailable", "Karbantartás", "about:blank", Map.of()
                )));
        var apiErr = presenter.loadSourceShelf("S-01-01").join();
        assertFalse(apiErr.success());
        assertEquals("Karbantartás", apiErr.message());

        // Célpolc hálózati hiba
        when(mockApi.findShelfByCode(anyString()))
                .thenReturn(CompletableFuture.failedFuture(new RuntimeException("Timeout")));
        var targetErr = presenter.loadTargetShelf("S-02-05").join();
        assertFalse(targetErr.success());
        assertTrue(targetErr.message().contains("Szerver nem érhető el"));
    }
}
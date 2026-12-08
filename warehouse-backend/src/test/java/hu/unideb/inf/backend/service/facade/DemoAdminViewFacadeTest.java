package hu.unideb.inf.backend.service.facade;

import hu.unideb.inf.backend.service.facade.dto.InventoryViewDto;
import hu.unideb.inf.backend.service.facade.dto.ShelfViewDto;
import hu.unideb.inf.backend.service.facade.dto.StockAlertDto;
import hu.unideb.inf.backend.service.facade.dto.WarehouseHierarchyDto;
import hu.unideb.inf.backend.service.facade.dto.ZoneHierarchyDto;
import hu.unideb.inf.backend.service.facade.dto.ZoneLoadDto;
import hu.unideb.inf.core.dto.AuditLogResponse;
import hu.unideb.inf.core.dto.InboundRequest;
import hu.unideb.inf.core.dto.InboundResponse;
import hu.unideb.inf.core.dto.ProductRequest;
import hu.unideb.inf.core.dto.ProductResponse;
import hu.unideb.inf.core.dto.ScrapRequest;
import hu.unideb.inf.core.dto.ShelfRequest;
import hu.unideb.inf.core.dto.ShelfResponse;
import hu.unideb.inf.core.dto.ShelfSuggestionResponse;
import hu.unideb.inf.core.dto.UserCreateRequest;
import hu.unideb.inf.core.dto.UserResponse;
import hu.unideb.inf.core.dto.WarehouseRequest;
import hu.unideb.inf.core.dto.WarehouseResponse;
import hu.unideb.inf.core.dto.ZoneRequest;
import hu.unideb.inf.core.dto.ZoneResponse;
import hu.unideb.inf.core.enums.InventoryStatus;
import hu.unideb.inf.core.enums.MovementType;
import hu.unideb.inf.core.enums.Role;
import hu.unideb.inf.core.enums.StorageType;
import hu.unideb.inf.core.enums.ZoneType;
import hu.unideb.inf.core.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DemoAdminViewFacadeTest {

    private DemoAdminViewFacade facade;

    @BeforeEach
    void setUp() {
        facade = new DemoAdminViewFacade();
    }

    @Test
    @DisplayName("Should return demo statistics")
    void testBasicStats() {
        assertThat(facade.getTotalProducts()).isEqualTo(4);
        assertThat(facade.getOccupancyRate()).isEqualTo("78%");
        assertThat(facade.getCriticalStockCount()).isEqualTo(5);
        assertThat(facade.getActiveTasksCount()).isEqualTo(12);
        assertThat(facade.getCurrentUsername()).isEqualTo("Adminisztrátor");
        assertThat(facade.getCurrentUserRole()).isEqualTo("Diszpécser");
    }

    @Test
    @DisplayName("Should return zone loads and format details correctly")
    void testZoneLoads() {
        List<ZoneLoadDto> loads = facade.getZoneLoads();
        assertThat(loads).hasSize(3);

        ZoneLoadDto normalZone = loads.get(0);
        assertThat(normalZone.name()).isEqualTo("A-Zóna (Száraz raktár - Normál)");
        assertThat(normalZone.currentWeight()).isEqualByComparingTo("4500.000");
        assertThat(normalZone.maxWeight()).isEqualByComparingTo("6000.000");
        assertThat(normalZone.percentage()).isEqualTo(75);
        assertThat(normalZone.critical()).isFalse();
        assertThat(normalZone.progressBarClass()).isEqualTo("bg-primary");
        assertThat(normalZone.detailsTextClass()).isEqualTo("text-muted");
        assertThat(normalZone.getDisplayDetails()).isEqualTo("4500 / 6000 kg (75%)");

        ZoneLoadDto criticalZone = loads.get(1);
        assertThat(criticalZone.critical()).isTrue();
        assertThat(criticalZone.getDisplayDetails()).contains("- Kritikus!");

        ZoneLoadDto nullWeightsZone = new ZoneLoadDto("Üres", null, null, 0, false, "bg-success", "text-muted");
        assertThat(nullWeightsZone.getDisplayDetails()).isEqualTo("0 / 0 kg (0%)");
    }

    @Test
    @DisplayName("Should return stock alerts with expected fields")
    void testStockAlerts() {
        List<StockAlertDto> alerts = facade.getStockAlerts();
        assertThat(alerts).hasSize(2);

        StockAlertDto alert1 = alerts.get(0);
        assertThat(alert1.title()).isEqualTo("Fékfolyadék DOT4 (SKU-1092)");
        assertThat(alert1.badgeText()).isEqualTo("Készlet: 3 db (Min: 10 db)");
        assertThat(alert1.badgeSeverity()).isEqualTo("danger");
        assertThat(alert1.location()).isNull();
        assertThat(alert1.actionLabel()).isEqualTo("Rendelés");

        StockAlertDto alert2 = alerts.get(1);
        assertThat(alert2.location()).isEqualTo("Polc: A-02-1");
        assertThat(alert2.actionLabel()).isNull();
    }

    @Test
    @DisplayName("Should return all products when no filters applied")
    void testGetProducts_noFilters() {
        List<ProductResponse> products = facade.getProducts(null, null);
        assertThat(products).hasSize(4);
    }

    @Test
    @DisplayName("Should filter products by query across sku, name and barcode")
    void testGetProducts_filterQuery() {
        List<ProductResponse> bySku = facade.getProducts("1092", null);
        assertThat(bySku).hasSize(1);
        assertThat(bySku.get(0).sku()).isEqualTo("SKU-1092");

        List<ProductResponse> byName = facade.getProducts("motorolaj", null);
        assertThat(byName).hasSize(1);
        assertThat(byName.get(0).sku()).isEqualTo("SKU-2044");

        List<ProductResponse> byBarcode = facade.getProducts("5901234567892", null);
        assertThat(byBarcode).hasSize(1);
        assertThat(byBarcode.get(0).sku()).isEqualTo("SKU-3011");
    }

    @Test
    @DisplayName("Should filter products by zone type")
    void testGetProducts_filterZoneType() {
        List<ProductResponse> hazardous = facade.getProducts(null, ZoneType.HAZARDOUS);
        assertThat(hazardous).hasSize(1);
        assertThat(hazardous.get(0).requiredZoneType()).isEqualTo(ZoneType.HAZARDOUS);

        List<ProductResponse> normal = facade.getProducts(null, ZoneType.NORMAL);
        assertThat(normal).hasSize(2);
    }

    @Test
    @DisplayName("Should find product by id or throw ResourceNotFoundException")
    void testGetProductById() {
        ProductResponse product = facade.getProductById(1L);
        assertThat(product.name()).isEqualTo("Fékfolyadék DOT4 500ml");

        assertThatThrownBy(() -> facade.getProductById(999L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("Should create product and assign generated id")
    void testCreateProduct() {
        ProductRequest req = new ProductRequest(
                "SKU-NEW",
                "5901234569999",
                "Új Termék",
                "Új leírás",
                BigDecimal.valueOf(2.5),
                BigDecimal.valueOf(0.003),
                false,
                ZoneType.NORMAL,
                5,
                true
        );

        ProductResponse created = facade.createProduct(req);
        assertThat(created.id()).isNotNull();
        assertThat(created.sku()).isEqualTo("SKU-NEW");
        assertThat(facade.getProductById(created.id())).isEqualTo(created);
    }

    @Test
    @DisplayName("Should update existing product or throw if not found")
    void testUpdateProduct() {
        ProductRequest updateReq = new ProductRequest(
                "SKU-1092-UPDATED",
                "5901234567890",
                "Fékfolyadék Frissített",
                "Friss leírás",
                BigDecimal.valueOf(0.7),
                BigDecimal.valueOf(0.001),
                true,
                ZoneType.HAZARDOUS,
                12,
                false
        );

        ProductResponse updated = facade.updateProduct(1L, updateReq);
        assertThat(updated.sku()).isEqualTo("SKU-1092-UPDATED");
        assertThat(updated.name()).isEqualTo("Fékfolyadék Frissített");
        assertThat(updated.active()).isFalse();

        assertThatThrownBy(() -> facade.updateProduct(999L, updateReq))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("Should return warehouse hierarchy with utilization bands")
    void testWarehouseHierarchyAndUtilization() {
        List<WarehouseHierarchyDto> hierarchy = facade.getWarehouseHierarchy();
        assertThat(hierarchy).hasSize(2);

        WarehouseHierarchyDto wh1 = hierarchy.get(0);
        assertThat(wh1.getWarehouse().code()).isEqualTo("WH-DEB-01");
        assertThat(wh1.getZoneCount()).isEqualTo(3);
        assertThat(wh1.getShelfCount()).isEqualTo(5);

        ZoneHierarchyDto normalZone = wh1.getZones().get(0);
        assertThat(normalZone.getZone().code()).isEqualTo("Z-NORM-A");
        assertThat(normalZone.getActiveShelfCount()).isEqualTo(2);

        ShelfViewDto lowShelf = normalZone.getShelves().get(0);
        assertThat(lowShelf.getUtilizationPercentage()).isEqualTo(45);
        assertThat(lowShelf.getUtilizationBarClass()).isEqualTo("bg-success");
        assertThat(lowShelf.getUtilizationBadgeClass()).contains("bg-success-subtle");
        assertThat(lowShelf.getUtilizationLabel()).isEqualTo("Normál (<70%)");

        ShelfViewDto midShelf = normalZone.getShelves().get(1);
        assertThat(midShelf.getUtilizationPercentage()).isEqualTo(80);
        assertThat(midShelf.getUtilizationBarClass()).isEqualTo("bg-warning");
        assertThat(midShelf.getUtilizationBadgeClass()).contains("bg-warning-subtle");
        assertThat(midShelf.getUtilizationLabel()).isEqualTo("Magas (70–90%)");

        ShelfViewDto highShelf = wh1.getZones().get(1).getShelves().get(0);
        assertThat(highShelf.getUtilizationPercentage()).isEqualTo(95);
        assertThat(highShelf.getUtilizationBarClass()).isEqualTo("bg-danger");
        assertThat(highShelf.getUtilizationBadgeClass()).contains("bg-danger-subtle");
        assertThat(highShelf.getUtilizationLabel()).isEqualTo("Kritikus (>90%)");
    }

    @Test
    @DisplayName("Should handle edge cases in ShelfViewDto and hierarchy DTOs")
    void testHierarchyDtoEdgeCases() {
        ShelfResponse zeroMax = new ShelfResponse(
                99L, 1L, "Z", "S-ZERO", StorageType.RACK, 1,
                BigDecimal.ZERO, null, null, BigDecimal.ONE, true, Instant.now(), Instant.now()
        );
        ShelfViewDto zeroDto = ShelfViewDto.from(zeroMax);
        assertThat(zeroDto.getWeightPercentage()).isZero();
        assertThat(zeroDto.getVolumePercentage()).isZero();
        assertThat(zeroDto.getBarWidthPercentage()).isZero();

        ShelfResponse overLoaded = new ShelfResponse(
                100L, 1L, "Z", "S-OVER", StorageType.RACK, 1,
                new BigDecimal("100.000"), new BigDecimal("1.000000"),
                new BigDecimal("150.000"), new BigDecimal("0.500000"),
                true, Instant.now(), Instant.now()
        );
        ShelfViewDto overDto = ShelfViewDto.from(overLoaded);
        assertThat(overDto.getUtilizationPercentage()).isEqualTo(150);
        assertThat(overDto.getBarWidthPercentage()).isEqualTo(100);

        ZoneHierarchyDto emptyZone = new ZoneHierarchyDto(null, null);
        assertThat(emptyZone.getShelfCount()).isZero();
        assertThat(emptyZone.getActiveShelfCount()).isZero();

        WarehouseHierarchyDto emptyWh = new WarehouseHierarchyDto(null, null);
        assertThat(emptyWh.getZoneCount()).isZero();
        assertThat(emptyWh.getShelfCount()).isZero();
    }

    @Test
    @DisplayName("Should support CRUD and toggle for warehouses, zones and shelves")
    void testWarehouseZoneShelfCrudAndToggle() {
        WarehouseResponse createdWh = facade.createWarehouse(
                new WarehouseRequest("WH-NEW", "Új Raktár", "Cím", null)
        );
        assertThat(createdWh.active()).isTrue();
        assertThat(facade.getWarehouses()).hasSize(3);

        WarehouseResponse updatedWh = facade.updateWarehouse(
                createdWh.id(),
                new WarehouseRequest("WH-NEW-2", "Módosított", "Új cím", null)
        );
        assertThat(updatedWh.code()).isEqualTo("WH-NEW-2");

        WarehouseResponse toggledWh = facade.toggleWarehouseActive(createdWh.id());
        assertThat(toggledWh.active()).isFalse();

        assertThatThrownBy(() -> facade.getWarehouseById(999L)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> facade.updateWarehouse(999L, new WarehouseRequest("X", "X", null, true)))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> facade.toggleWarehouseActive(999L)).isInstanceOf(ResourceNotFoundException.class);

        ZoneResponse createdZone = facade.createZone(
                new ZoneRequest(createdWh.id(), "Z-NEW", "Új Zóna", ZoneType.HAZARDOUS, null)
        );
        assertThat(createdZone.active()).isTrue();
        assertThat(facade.getZones()).hasSize(5);

        ZoneResponse updatedZone = facade.updateZone(
                createdZone.id(),
                new ZoneRequest(createdWh.id(), "Z-NEW-2", "Módosított Zóna", ZoneType.CHILLED, null)
        );
        assertThat(updatedZone.zoneType()).isEqualTo(ZoneType.CHILLED);

        ZoneResponse toggledZone = facade.toggleZoneActive(createdZone.id());
        assertThat(toggledZone.active()).isFalse();

        assertThatThrownBy(() -> facade.getZoneById(999L)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> facade.updateZone(999L, new ZoneRequest(1L, "Z", "Z", ZoneType.NORMAL, true)))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> facade.toggleZoneActive(999L)).isInstanceOf(ResourceNotFoundException.class);

        ShelfResponse createdShelf = facade.createShelf(
                new ShelfRequest(createdZone.id(), "S-NEW-1", StorageType.GROUND, 2,
                        new BigDecimal("1000.000"), new BigDecimal("5.000000"), null)
        );
        assertThat(createdShelf.active()).isTrue();
        assertThat(createdShelf.zoneCode()).isEqualTo("Z-NEW-2");

        ShelfResponse updatedShelf = facade.updateShelf(
                createdShelf.id(),
                new ShelfRequest(createdZone.id(), "S-NEW-1", StorageType.RACK, 4,
                        new BigDecimal("1200.000"), new BigDecimal("6.000000"), null)
        );
        assertThat(updatedShelf.storageType()).isEqualTo(StorageType.RACK);
        assertThat(updatedShelf.maxTiers()).isEqualTo(4);

        ShelfResponse toggledShelf = facade.toggleShelfActive(createdShelf.id());
        assertThat(toggledShelf.active()).isFalse();

        assertThatThrownBy(() -> facade.updateShelf(
                1L,
                new ShelfRequest(1L, "A-01-1", StorageType.RACK, 4,
                        new BigDecimal("100.000"), new BigDecimal("3.000000"), true)
        )).isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> facade.updateShelf(
                1L,
                new ShelfRequest(1L, "A-01-1", StorageType.RACK, 4,
                        new BigDecimal("1000.000"), new BigDecimal("0.500000"), true)
        )).isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> facade.getShelfById(999L)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> facade.updateShelf(
                999L,
                new ShelfRequest(1L, "X", StorageType.RACK, 1, BigDecimal.TEN, BigDecimal.ONE, true)
        )).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> facade.toggleShelfActive(999L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("Should list and filter inventory items and expose InventoryViewDto helpers")
    void testInventoryFilteringAndViewDto() {
        assertThat(facade.getShelves()).hasSize(6);
        assertThat(facade.getInventoryItems(null, null, null)).hasSize(4);
        assertThat(facade.getInventoryItems("LOT-44", null, null)).hasSize(1);
        assertThat(facade.getInventoryItems("C-01-1", null, null)).hasSize(1);
        assertThat(facade.getInventoryItems("motorolaj", 1L, ZoneType.NORMAL)).hasSize(1);
        assertThat(facade.getInventoryItems("SKU-3011", null, ZoneType.CHILLED)).hasSize(1);

        LocalDate today = LocalDate.now();
        InventoryViewDto noExpiry = new InventoryViewDto(
                99L, 2L, "SKU-X", "Termék", ZoneType.NORMAL,
                1L, "A-01-1", "Z-NORM-A", 0, "LOT-NONE",
                null, 5, 10, InventoryStatus.STORED, Instant.now()
        );
        assertThat(noExpiry.getAvailableQuantity()).isZero();
        assertThat(noExpiry.isExpired(today)).isFalse();
        assertThat(noExpiry.isExpiringSoon(today)).isFalse();
        assertThat(noExpiry.getExpiryLabel(today)).isEqualTo("Nincs lejárat");
        assertThat(noExpiry.getExpiryBadgeClass(today)).contains("bg-light");

        InventoryViewDto expired = facade.getExpiredInventoryItems().get(0);
        assertThat(expired.isExpired(today)).isTrue();
        assertThat(expired.getExpiryLabel(today)).isEqualTo("Lejárt");
        assertThat(expired.getExpiryBadgeClass(today)).contains("bg-danger-subtle");

        InventoryViewDto soon = facade.getInventoryItems("LOT-44", null, null).get(0);
        assertThat(soon.isExpiringSoon(today)).isTrue();
        assertThat(soon.getExpiryLabel(today)).isEqualTo("Hamarosan lejár");
        assertThat(soon.getExpiryBadgeClass(today)).contains("bg-warning-subtle");

        InventoryViewDto valid = facade.getInventoryItems("LOT-OIL-2027-01", null, null).get(0);
        assertThat(valid.getExpiryLabel(today)).isEqualTo("Érvényes");
        assertThat(valid.getExpiryBadgeClass(today)).contains("bg-success-subtle");
    }

    @Test
    @DisplayName("Should suggest best-fit shelves and handle inbound creation, merge and validation errors")
    void testShelfSuggestionAndInbound() {
        assertThat(facade.suggestShelves(null, 5)).isEmpty();
        assertThat(facade.suggestShelves(2L, 0)).isEmpty();

        List<ShelfSuggestionResponse> suggestions = facade.suggestShelves(2L, 10);
        assertThat(suggestions).hasSize(2);
        assertThat(suggestions.get(0).shelfCode()).isEqualTo("A-02-1");
        assertThat(suggestions.get(1).shelfCode()).isEqualTo("A-01-1");

        assertThat(facade.suggestShelves(2L, 1000)).isEmpty();

        InboundResponse created = facade.registerInbound(new InboundRequest(
                2L, 1L, null, "LOT-NEW-99", LocalDate.now().plusDays(90), 5
        ));
        assertThat(created.tierLevel()).isZero();
        assertThat(created.quantity()).isEqualTo(5);

        InboundResponse merged = facade.registerInbound(new InboundRequest(
                2L, 1L, 0, "LOT-NEW-99", null, 3
        ));
        assertThat(merged.inventoryItemId()).isEqualTo(created.inventoryItemId());
        assertThat(merged.quantity()).isEqualTo(8);

        assertThatThrownBy(() -> facade.registerInbound(new InboundRequest(
                4L, 1L, 0, "LOT-X", null, 1
        ))).isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> facade.registerInbound(new InboundRequest(
                2L, 6L, 0, "LOT-X", null, 1
        ))).isInstanceOf(IllegalArgumentException.class);

        ShelfResponse shelfInInactiveZone = facade.createShelf(new ShelfRequest(
                4L, "D-02-G", StorageType.GROUND, 1,
                new BigDecimal("500.000"), new BigDecimal("2.000000"), true
        ));
        assertThatThrownBy(() -> facade.registerInbound(new InboundRequest(
                2L, shelfInInactiveZone.id(), 0, "LOT-X", null, 1
        ))).isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> facade.registerInbound(new InboundRequest(
                2L, 3L, 0, "LOT-X", null, 1
        ))).isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> facade.registerInbound(new InboundRequest(
                2L, 1L, 10, "LOT-X", null, 1
        ))).isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> facade.registerInbound(new InboundRequest(
                1L, 5L, 0, "LOT-NOEXP", null, 1
        ))).isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> facade.registerInbound(new InboundRequest(
                2L, 2L, 0, "LOT-HEAVY", null, 100
        ))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("Should scrap available stock, deplete at zero, protect reserved stock and validate reason")
    void testScrapInventoryAndHistory() {
        assertThat(facade.getExpiredInventoryItems()).hasSize(2);
        assertThat(facade.getScrapHistory()).hasSize(2);

        AuditLogResponse partial = facade.scrapInventory(new ScrapRequest(1L, 5, "Sérült csomagolás"));
        assertThat(partial.movementType()).isEqualTo(MovementType.SCRAP);
        assertThat(partial.quantity()).isEqualTo(5);
        assertThat(partial.reason()).isEqualTo("Sérült csomagolás");
        assertThat(facade.getScrapHistory()).hasSize(3);

        facade.scrapInventory(new ScrapRequest(1L, 10, "Teljes selejtezés"));
        InventoryViewDto depleted = facade.getInventoryItems("LOT-DOT4-2026-01", null, null).get(0);
        assertThat(depleted.quantity()).isZero();
        assertThat(depleted.status()).isEqualTo(InventoryStatus.DEPLETED);
        assertThat(facade.getExpiredInventoryItems()).hasSize(1);

        assertThatThrownBy(() -> facade.scrapInventory(new ScrapRequest(3L, 21, "Túl sok")))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> facade.scrapInventory(new ScrapRequest(3L, 1, "   ")))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> facade.scrapInventory(new ScrapRequest(3L, 0, "Nulla")))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> facade.scrapInventory(new ScrapRequest(999L, 1, "Hiányzik")))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("Should filter audit logs by movement type, sku/name and date range")
    void testAuditLogFiltering() {
        assertThat(facade.getAuditLogs(null, null, null, null)).hasSize(6);
        assertThat(facade.getAuditLogs(MovementType.SCRAP, null, null, null)).hasSize(2);
        assertThat(facade.getAuditLogs(null, "SKU-2044", null, null)).hasSize(2);
        assertThat(facade.getAuditLogs(null, "motorolaj", null, null)).hasSize(2);
        assertThat(facade.getAuditLogs(
                null,
                null,
                LocalDate.of(2026, 10, 14),
                LocalDate.of(2026, 10, 16)
        )).hasSize(3);
        assertThat(facade.getAuditLogs(
                MovementType.PICKING,
                "SKU-3011",
                LocalDate.of(2026, 10, 16),
                LocalDate.of(2026, 10, 16)
        )).hasSize(1);
    }

    @Test
    @DisplayName("Should list, create and toggle users and reject duplicate usernames")
    void testUserManagement() {
        assertThat(facade.getUsers()).hasSize(4);

        UserResponse created = facade.createUser(new UserCreateRequest(
                "kiss.peter", "Secret123!", "Kiss Péter", Role.WORKER, null
        ));
        assertThat(created.username()).isEqualTo("kiss.peter");
        assertThat(created.active()).isTrue();
        assertThat(facade.getUsers()).hasSize(5);

        assertThatThrownBy(() -> facade.createUser(new UserCreateRequest(
                "ADMIN", "Secret123!", "Duplikált", Role.ADMIN, true
        ))).isInstanceOf(IllegalArgumentException.class);

        UserResponse toggled = facade.toggleUserActive(created.id());
        assertThat(toggled.active()).isFalse();

        assertThatThrownBy(() -> facade.toggleUserActive(999L))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}

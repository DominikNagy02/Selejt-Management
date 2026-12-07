package hu.unideb.inf.backend.service.facade;

import hu.unideb.inf.backend.model.entity.TaskEntity;
import hu.unideb.inf.backend.repository.TaskRepository;
import hu.unideb.inf.backend.service.facade.dto.InventoryViewDto;
import hu.unideb.inf.backend.service.facade.dto.StockAlertDto;
import hu.unideb.inf.backend.service.facade.dto.WarehouseHierarchyDto;
import hu.unideb.inf.backend.service.facade.dto.ZoneLoadDto;
import hu.unideb.inf.backend.service.masterdata.ProductService;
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
import hu.unideb.inf.core.enums.MovementType;
import hu.unideb.inf.core.enums.Role;
import hu.unideb.inf.core.enums.StorageType;
import hu.unideb.inf.core.enums.TaskStatus;
import hu.unideb.inf.core.enums.TaskType;
import hu.unideb.inf.core.enums.ZoneType;
import hu.unideb.inf.core.exception.WmsBusinessException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class LiveAdminViewFacadeIntegrationTest {

    @Autowired
    private AdminViewFacade adminViewFacade;

    @Autowired
    private ProductService productService;

    @Autowired
    private TaskRepository taskRepository;

    @Autowired
    private Clock clock;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Should wire LiveAdminViewFacade as primary bean and share live database with REST services")
    void sharesLiveDatabaseBetweenWebAdminAndRestServices() {
        assertThat(adminViewFacade).isInstanceOf(LiveAdminViewFacade.class);

        UserResponse admin = adminViewFacade.createUser(new UserCreateRequest(
                "live_admin", "Admin123!", "Élő Admin", Role.ADMIN, true
        ));
        UserResponse worker = adminViewFacade.createUser(new UserCreateRequest(
                "live_worker", "Worker123!", "Élő Raktáros", Role.WORKER, true
        ));
        authenticate("live_admin", "ROLE_ADMIN");

        assertThat(adminViewFacade.getCurrentUsername()).isEqualTo("Élő Admin");
        assertThat(adminViewFacade.getCurrentUserRole()).isEqualTo("Adminisztrátor");
        assertThat(adminViewFacade.getUsers()).extracting(UserResponse::username)
                .contains("live_admin", "live_worker");

        UserResponse deactivatedWorker = adminViewFacade.toggleUserActive(worker.id());
        assertThat(deactivatedWorker.active()).isFalse();
        UserResponse reactivatedWorker = adminViewFacade.toggleUserActive(worker.id());
        assertThat(reactivatedWorker.active()).isTrue();

        WarehouseResponse warehouse = adminViewFacade.createWarehouse(new WarehouseRequest(
                "WH-LIVE-01", "Élő Központi Raktár", "Debrecen, Kassai út 26.", true
        ));
        ZoneResponse zone = adminViewFacade.createZone(new ZoneRequest(
                warehouse.id(), "Z-LIVE-01", "Normál Zóna", ZoneType.NORMAL, true
        ));
        ShelfResponse shelf = adminViewFacade.createShelf(new ShelfRequest(
                zone.id(), "S-LIVE-01", StorageType.RACK, 3,
                new BigDecimal("100.000"), new BigDecimal("5.000000"), true
        ));
        ShelfResponse emptyShelf = adminViewFacade.createShelf(new ShelfRequest(
                zone.id(), "S-LIVE-02", StorageType.GROUND, 1,
                new BigDecimal("100.000"), new BigDecimal("5.000000"), true
        ));

        ProductResponse product = adminViewFacade.createProduct(new ProductRequest(
                "SKU-LIVE-01", "5999000000011", "Élő Termék", "Leírás",
                new BigDecimal("2.000"), new BigDecimal("0.010000"),
                false, ZoneType.NORMAL, 25, true
        ));

        // REST / JavaFX product lookup by barcode immediately finds the product created in Web Admin
        ProductResponse foundViaService = productService.findByBarcode("5999000000011");
        assertThat(foundViaService.id()).isEqualTo(product.id());
        assertThat(adminViewFacade.getTotalProducts()).isGreaterThanOrEqualTo(1);
        assertThat(adminViewFacade.getProductById(product.id()).sku()).isEqualTo("SKU-LIVE-01");
        assertThat(adminViewFacade.getProducts("5999000000011", ZoneType.NORMAL)).hasSize(1);

        ProductResponse updatedProduct = adminViewFacade.updateProduct(product.id(), new ProductRequest(
                "SKU-LIVE-01", "5999000000011", "Élő Termék Módosítva", "Frissített",
                new BigDecimal("2.000"), new BigDecimal("0.010000"),
                false, ZoneType.NORMAL, 25, true
        ));
        assertThat(updatedProduct.name()).isEqualTo("Élő Termék Módosítva");

        List<ShelfSuggestionResponse> suggestions = adminViewFacade.suggestShelves(product.id(), 10);
        assertThat(suggestions).isNotEmpty();
        assertThat(adminViewFacade.suggestShelves(null, 10)).isEmpty();
        assertThat(adminViewFacade.suggestShelves(product.id(), 0)).isEmpty();

        LocalDate today = LocalDate.now(clock);
        InboundResponse expiredInbound = adminViewFacade.registerInbound(new InboundRequest(
                product.id(), shelf.id(), 0, "LOT-LIVE-EXP", today.minusDays(2), 10
        ));
        adminViewFacade.registerInbound(new InboundRequest(
                product.id(), shelf.id(), 1, "LOT-LIVE-SOON", today.plusDays(5), 10
        ));

        List<InventoryViewDto> items = adminViewFacade.getInventoryItems("LOT-LIVE", shelf.id(), ZoneType.NORMAL);
        assertThat(items).hasSize(2);
        assertThat(adminViewFacade.getExpiredInventoryItems())
                .extracting(InventoryViewDto::batchNumber)
                .contains("LOT-LIVE-EXP");

        // Dashboard metrics & alerts reflect real DB state (20 items * 2kg = 40kg / 200kg = 20%, below min 25)
        assertThat(adminViewFacade.getOccupancyRate()).isEqualTo("20%");
        assertThat(adminViewFacade.getCriticalStockCount()).isGreaterThanOrEqualTo(1);
        List<ZoneLoadDto> zoneLoads = adminViewFacade.getZoneLoads();
        assertThat(zoneLoads).anySatisfy(zl -> {
            assertThat(zl.name()).contains("Z-LIVE-01");
            assertThat(zl.percentage()).isEqualTo(20);
        });
        List<StockAlertDto> alerts = adminViewFacade.getStockAlerts();
        assertThat(alerts).anyMatch(a -> a.title().contains("SKU-LIVE-01"));
        assertThat(alerts).anyMatch(a -> a.title().contains("LOT-LIVE-EXP"));
        assertThat(alerts).anyMatch(a -> a.title().contains("LOT-LIVE-SOON"));

        // Active tasks count reflects real tasks table
        TaskEntity pendingTask = new TaskEntity(
                TaskType.PUTAWAY, TaskStatus.PENDING, 1, null, worker.id(), admin.id(), "Teszt feladat"
        );
        taskRepository.saveAndFlush(pendingTask);
        assertThat(adminViewFacade.getActiveTasksCount()).isGreaterThanOrEqualTo(1);

        // Scrap updates live DB and records real audit log with current user
        AuditLogResponse scrapEntry = adminViewFacade.scrapInventory(new ScrapRequest(
                expiredInbound.inventoryItemId(), 4, "Lejárt sarzs selejtezése"
        ));
        assertThat(scrapEntry.movementType()).isEqualTo(MovementType.SCRAP);
        assertThat(scrapEntry.quantity()).isEqualTo(4);
        assertThat(scrapEntry.performedByUsername()).isEqualTo("live_admin");

        assertThat(adminViewFacade.getScrapHistory()).isNotEmpty();
        assertThat(adminViewFacade.getAuditLogs(MovementType.SCRAP, "SKU-LIVE-01", today.minusDays(1), today.plusDays(1)))
                .hasSize(1);

        // Hierarchy & CRUD / toggle operations
        List<WarehouseHierarchyDto> hierarchy = adminViewFacade.getWarehouseHierarchy();
        assertThat(hierarchy).anyMatch(h -> h.warehouse().id().equals(warehouse.id()) && h.getShelfCount() == 2);

        assertThat(adminViewFacade.getWarehouseById(warehouse.id()).code()).isEqualTo("WH-LIVE-01");
        assertThat(adminViewFacade.updateWarehouse(warehouse.id(), new WarehouseRequest(
                "WH-LIVE-01", "Élő Raktár 2", "Új cím", true
        )).name()).isEqualTo("Élő Raktár 2");

        assertThat(adminViewFacade.getZoneById(zone.id()).code()).isEqualTo("Z-LIVE-01");
        assertThat(adminViewFacade.updateZone(zone.id(), new ZoneRequest(
                warehouse.id(), "Z-LIVE-01", "Normál Zóna 2", ZoneType.NORMAL, true
        )).name()).isEqualTo("Normál Zóna 2");

        assertThat(adminViewFacade.getShelfById(emptyShelf.id()).code()).isEqualTo("S-LIVE-02");
        assertThat(adminViewFacade.updateShelf(emptyShelf.id(), new ShelfRequest(
                zone.id(), "S-LIVE-02", StorageType.GROUND, 2,
                new BigDecimal("120.000"), new BigDecimal("6.000000"), true
        )).maxTiers()).isEqualTo(2);

        // Occupied shelf cannot reduce maxWeightKg below current load via real ShelfService
        assertThatThrownBy(() -> adminViewFacade.updateShelf(shelf.id(), new ShelfRequest(
                zone.id(), "S-LIVE-01", StorageType.RACK, 3,
                new BigDecimal("10.000"), new BigDecimal("5.000000"), true
        ))).isInstanceOf(WmsBusinessException.class);

        // Shelf, zone, and warehouse can be deactivated and reactivated
        assertThat(adminViewFacade.toggleShelfActive(emptyShelf.id()).active()).isFalse();
        assertThat(adminViewFacade.toggleShelfActive(emptyShelf.id()).active()).isTrue();
        assertThat(adminViewFacade.toggleZoneActive(zone.id()).active()).isFalse();
        assertThat(adminViewFacade.toggleZoneActive(zone.id()).active()).isTrue();
        assertThat(adminViewFacade.toggleWarehouseActive(warehouse.id()).active()).isFalse();
        assertThat(adminViewFacade.toggleWarehouseActive(warehouse.id()).active()).isTrue();
    }

    @Test
    @DisplayName("Should resolve current user display name and role labels cleanly for all roles and anonymous context")
    void resolvesCurrentUserDisplayNameAndRoleFallbacks() {
        SecurityContextHolder.clearContext();
        assertThat(adminViewFacade.getCurrentUsername()).isEqualTo("Vendég");
        assertThat(adminViewFacade.getCurrentUserRole()).isEqualTo("Felhasználó");

        authenticate("unknown_dispatcher", "ROLE_DISPATCHER");
        assertThat(adminViewFacade.getCurrentUsername()).isEqualTo("unknown_dispatcher");
        assertThat(adminViewFacade.getCurrentUserRole()).isEqualTo("Diszpécser");

        authenticate("unknown_worker", "ROLE_WORKER");
        assertThat(adminViewFacade.getCurrentUserRole()).isEqualTo("Raktáros");

        authenticate("unknown_admin", "ROLE_ADMIN");
        assertThat(adminViewFacade.getCurrentUserRole()).isEqualTo("Adminisztrátor");
    }

    private void authenticate(String username, String authority) {
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                username,
                "N/A",
                List.of(new SimpleGrantedAuthority(authority))
        );
        SecurityContextHolder.getContext().setAuthentication(auth);
    }
}

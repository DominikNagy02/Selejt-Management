package hu.unideb.inf.backend.service.facade;

import hu.unideb.inf.backend.service.facade.dto.InventoryViewDto;
import hu.unideb.inf.backend.service.facade.dto.StockAlertDto;
import hu.unideb.inf.backend.service.facade.dto.WarehouseHierarchyDto;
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
import hu.unideb.inf.core.enums.MovementType;
import hu.unideb.inf.core.enums.ZoneType;

import java.time.LocalDate;
import java.util.List;

public interface AdminViewFacade {

    int getTotalProducts();

    String getOccupancyRate();

    int getCriticalStockCount();

    int getActiveTasksCount();

    List<ZoneLoadDto> getZoneLoads();

    List<StockAlertDto> getStockAlerts();

    String getCurrentUsername();

    String getCurrentUserRole();

    List<ProductResponse> getProducts(String query, ZoneType zoneType);

    ProductResponse getProductById(Long id);

    ProductResponse createProduct(ProductRequest request);

    ProductResponse updateProduct(Long id, ProductRequest request);

    List<WarehouseHierarchyDto> getWarehouseHierarchy();

    List<WarehouseResponse> getWarehouses();

    WarehouseResponse getWarehouseById(Long id);

    WarehouseResponse createWarehouse(WarehouseRequest request);

    WarehouseResponse updateWarehouse(Long id, WarehouseRequest request);

    WarehouseResponse toggleWarehouseActive(Long id);

    List<ZoneResponse> getZones();

    ZoneResponse getZoneById(Long id);

    ZoneResponse createZone(ZoneRequest request);

    ZoneResponse updateZone(Long id, ZoneRequest request);

    ZoneResponse toggleZoneActive(Long id);

    List<ShelfResponse> getShelves();

    ShelfResponse getShelfById(Long id);

    ShelfResponse createShelf(ShelfRequest request);

    ShelfResponse updateShelf(Long id, ShelfRequest request);

    ShelfResponse toggleShelfActive(Long id);

    List<InventoryViewDto> getInventoryItems(String query, Long shelfId, ZoneType zoneType);

    List<ShelfSuggestionResponse> suggestShelves(Long productId, int quantity);

    InboundResponse registerInbound(InboundRequest request);

    List<InventoryViewDto> getExpiredInventoryItems();

    List<AuditLogResponse> getScrapHistory();

    AuditLogResponse scrapInventory(ScrapRequest request);

    List<AuditLogResponse> getAuditLogs(MovementType movementType, String sku, LocalDate fromDate, LocalDate toDate);

    List<UserResponse> getUsers();

    UserResponse createUser(UserCreateRequest request);

    UserResponse toggleUserActive(Long id);
}

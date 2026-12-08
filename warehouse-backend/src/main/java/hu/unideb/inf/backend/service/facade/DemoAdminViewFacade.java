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
import hu.unideb.inf.shared.schemas.ValidationConstants;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

@Service
@Profile("demo")
public class DemoAdminViewFacade implements AdminViewFacade {

    private final Clock clock;

    private final List<ZoneLoadDto> zoneLoads = List.of(
            new ZoneLoadDto("A-Zóna (Száraz raktár - Normál)", new BigDecimal("4500.000"), new BigDecimal("6000.000"), 75, false, "bg-primary", "text-muted"),
            new ZoneLoadDto("B-Zóna (Hűtött raktár)", new BigDecimal("1920.000"), new BigDecimal("2000.000"), 96, true, "bg-danger", "text-danger fw-bold"),
            new ZoneLoadDto("C-Zóna (Veszélyes anyagok)", new BigDecimal("320.000"), new BigDecimal("1500.000"), 21, false, "bg-success", "text-muted")
    );

    private final List<StockAlertDto> stockAlerts = List.of(
            new StockAlertDto("Fékfolyadék DOT4 (SKU-1092)", "Készlet: 3 db (Min: 10 db)", "danger", null, "Rendelés"),
            new StockAlertDto("Szintetikus Motorolaj 5W30 (Lot-44)", "Lejár: 14 napon belül", "warning", "Polc: A-02-1", null)
    );

    private final List<ProductResponse> products = new CopyOnWriteArrayList<>(List.of(
            new ProductResponse(
                    1L,
                    "SKU-1092",
                    "5901234567890",
                    "Fékfolyadék DOT4 500ml",
                    "Nagy teljesítményű szintetikus fékfolyadék",
                    BigDecimal.valueOf(0.600).setScale(3),
                    BigDecimal.valueOf(0.000800).setScale(6),
                    true,
                    ZoneType.HAZARDOUS,
                    10,
                    true,
                    Instant.parse("2026-10-01T10:00:00Z"),
                    Instant.parse("2026-10-01T10:00:00Z")
            ),
            new ProductResponse(
                    2L,
                    "SKU-2044",
                    "5901234567891",
                    "Szintetikus Motorolaj 5W30 4L",
                    "Prémium minőségű motorolaj személygépkocsikhoz",
                    BigDecimal.valueOf(3.800).setScale(3),
                    BigDecimal.valueOf(0.004500).setScale(6),
                    false,
                    ZoneType.NORMAL,
                    20,
                    true,
                    Instant.parse("2026-10-02T11:00:00Z"),
                    Instant.parse("2026-10-02T11:00:00Z")
            ),
            new ProductResponse(
                    3L,
                    "SKU-3011",
                    "5901234567892",
                    "Hűtőfolyadék Koncentrátum -35C 1L",
                    "Alumíniumbarát fagyálló hűtőfolyadék",
                    BigDecimal.valueOf(1.150).setScale(3),
                    BigDecimal.valueOf(0.001200).setScale(6),
                    false,
                    ZoneType.CHILLED,
                    15,
                    true,
                    Instant.parse("2026-10-03T09:30:00Z"),
                    Instant.parse("2026-10-03T09:30:00Z")
            ),
            new ProductResponse(
                    4L,
                    "SKU-4050",
                    "5901234567893",
                    "Szélvédőmosó Folyadék Téli -20C 5L",
                    "Dér- és jégoldó szélvédőmosó",
                    BigDecimal.valueOf(5.000).setScale(3),
                    BigDecimal.valueOf(0.006000).setScale(6),
                    false,
                    ZoneType.NORMAL,
                    30,
                    false,
                    Instant.parse("2026-10-04T14:15:00Z"),
                    Instant.parse("2026-10-04T14:15:00Z")
            )
    ));

    private final List<WarehouseResponse> warehouses = new CopyOnWriteArrayList<>(List.of(
            new WarehouseResponse(
                    1L,
                    "WH-DEB-01",
                    "Debrecen Központi Raktár",
                    "4030 Debrecen, Logisztikai park 12.",
                    true,
                    Instant.parse("2026-10-01T08:00:00Z"),
                    Instant.parse("2026-10-01T08:00:00Z")
            ),
            new WarehouseResponse(
                    2L,
                    "WH-DEB-02",
                    "Debrecen Külső Telephely",
                    "4031 Debrecen, Nyugati ipari út 4.",
                    true,
                    Instant.parse("2026-10-02T08:00:00Z"),
                    Instant.parse("2026-10-02T08:00:00Z")
            )
    ));

    private final List<ZoneResponse> zones = new CopyOnWriteArrayList<>(List.of(
            new ZoneResponse(
                    1L, 1L, "Z-NORM-A", "A-Zóna (Száraz raktár)", ZoneType.NORMAL, true,
                    Instant.parse("2026-10-01T08:10:00Z"), Instant.parse("2026-10-01T08:10:00Z")
            ),
            new ZoneResponse(
                    2L, 1L, "Z-CHILL-B", "B-Zóna (Hűtött raktár)", ZoneType.CHILLED, true,
                    Instant.parse("2026-10-01T08:20:00Z"), Instant.parse("2026-10-01T08:20:00Z")
            ),
            new ZoneResponse(
                    3L, 1L, "Z-HAZ-C", "C-Zóna (Veszélyes anyagok)", ZoneType.HAZARDOUS, true,
                    Instant.parse("2026-10-01T08:30:00Z"), Instant.parse("2026-10-01T08:30:00Z")
            ),
            new ZoneResponse(
                    4L, 2L, "Z-RES-D", "D-Zóna (Tartalék tároló)", ZoneType.NORMAL, false,
                    Instant.parse("2026-10-02T08:10:00Z"), Instant.parse("2026-10-02T08:10:00Z")
            )
    ));

    private final List<ShelfResponse> shelves = new CopyOnWriteArrayList<>(List.of(
            new ShelfResponse(
                    1L, 1L, "Z-NORM-A", "A-01-1", StorageType.RACK, 4,
                    BigDecimal.valueOf(1000.000).setScale(3), BigDecimal.valueOf(3.000000).setScale(6),
                    BigDecimal.valueOf(450.000).setScale(3), BigDecimal.valueOf(1.200000).setScale(6),
                    true, Instant.parse("2026-10-01T09:00:00Z"), Instant.parse("2026-10-01T09:00:00Z")
            ),
            new ShelfResponse(
                    2L, 1L, "Z-NORM-A", "A-02-1", StorageType.RACK, 3,
                    BigDecimal.valueOf(1000.000).setScale(3), BigDecimal.valueOf(3.000000).setScale(6),
                    BigDecimal.valueOf(800.000).setScale(3), BigDecimal.valueOf(2.400000).setScale(6),
                    true, Instant.parse("2026-10-01T09:05:00Z"), Instant.parse("2026-10-01T09:05:00Z")
            ),
            new ShelfResponse(
                    3L, 2L, "Z-CHILL-B", "B-01-1", StorageType.RACK, 3,
                    BigDecimal.valueOf(1000.000).setScale(3), BigDecimal.valueOf(3.000000).setScale(6),
                    BigDecimal.valueOf(950.000).setScale(3), BigDecimal.valueOf(2.850000).setScale(6),
                    true, Instant.parse("2026-10-01T09:10:00Z"), Instant.parse("2026-10-01T09:10:00Z")
            ),
            new ShelfResponse(
                    4L, 2L, "Z-CHILL-B", "B-02-G", StorageType.GROUND, 2,
                    BigDecimal.valueOf(2000.000).setScale(3), BigDecimal.valueOf(6.000000).setScale(6),
                    BigDecimal.valueOf(1500.000).setScale(3), BigDecimal.valueOf(4.200000).setScale(6),
                    true, Instant.parse("2026-10-01T09:15:00Z"), Instant.parse("2026-10-01T09:15:00Z")
            ),
            new ShelfResponse(
                    5L, 3L, "Z-HAZ-C", "C-01-1", StorageType.RACK, 2,
                    BigDecimal.valueOf(800.000).setScale(3), BigDecimal.valueOf(2.000000).setScale(6),
                    BigDecimal.valueOf(200.000).setScale(3), BigDecimal.valueOf(0.500000).setScale(6),
                    true, Instant.parse("2026-10-01T09:20:00Z"), Instant.parse("2026-10-01T09:20:00Z")
            ),
            new ShelfResponse(
                    6L, 4L, "Z-RES-D", "D-01-G", StorageType.GROUND, 1,
                    BigDecimal.valueOf(3000.000).setScale(3), BigDecimal.valueOf(10.000000).setScale(6),
                    BigDecimal.valueOf(0.000).setScale(3), BigDecimal.valueOf(0.000000).setScale(6),
                    false, Instant.parse("2026-10-02T09:00:00Z"), Instant.parse("2026-10-02T09:00:00Z")
            )
    ));

    private final List<InventoryViewDto> inventoryItems;
    private final List<AuditLogResponse> auditLogs = new CopyOnWriteArrayList<>(List.of(
            new AuditLogResponse(
                    1L, MovementType.SCRAP, 1L, "SKU-1092", "Fékfolyadék DOT4 500ml",
                    1L, 5L, "C-01-1", 0, null, null, null,
                    4, "Sérült csomagolás áruátvétel közben", null, 1L, "Adminisztrátor",
                    Instant.parse("2026-10-10T11:30:00Z")
            ),
            new AuditLogResponse(
                    2L, MovementType.SCRAP, 3L, "SKU-3011", "Hűtőfolyadék Koncentrátum -35C 1L",
                    3L, 3L, "B-01-1", 0, null, null, null,
                    2, "Lejárt szavatossági idő", null, 1L, "Adminisztrátor",
                    Instant.parse("2026-10-14T15:45:00Z")
            ),
            new AuditLogResponse(
                    3L, MovementType.INBOUND, 2L, "SKU-2044", "Szintetikus Motorolaj 5W30 4L",
                    4L, null, null, null, 1L, "A-01-1", 2,
                    60, "Beszállítói bevételezés", null, 2L, "dispatcher",
                    Instant.parse("2026-10-12T09:00:00Z")
            ),
            new AuditLogResponse(
                    4L, MovementType.TRANSFER, 2L, "SKU-2044", "Szintetikus Motorolaj 5W30 4L",
                    2L, 1L, "A-01-1", 0, 2L, "A-02-1", 1,
                    15, "Belső polcrendezés", 101L, 3L, "worker",
                    Instant.parse("2026-10-15T08:20:00Z")
            ),
            new AuditLogResponse(
                    5L, MovementType.PICKING, 3L, "SKU-3011", "Hűtőfolyadék Koncentrátum -35C 1L",
                    3L, 3L, "B-01-1", 0, null, null, null,
                    10, "FEFO komissiózás (DO-2026-042)", 102L, 3L, "worker",
                    Instant.parse("2026-10-16T13:10:00Z")
            ),
            new AuditLogResponse(
                    6L, MovementType.ADJUSTMENT, 1L, "SKU-1092", "Fékfolyadék DOT4 500ml",
                    1L, 5L, "C-01-1", 0, 5L, "C-01-1", 0,
                    1, "Leltári korrekció", null, 1L, "Adminisztrátor",
                    Instant.parse("2026-10-17T09:40:00Z")
            )
    ));

    private final List<UserResponse> users = new CopyOnWriteArrayList<>(List.of(
            new UserResponse(
                    1L, "admin", "Rendszer Adminisztrátor", Role.ADMIN, true,
                    Instant.parse("2026-10-01T08:00:00Z"), Instant.parse("2026-10-01T08:00:00Z")
            ),
            new UserResponse(
                    2L, "dispatcher", "Központi Diszpécser", Role.DISPATCHER, true,
                    Instant.parse("2026-10-01T08:15:00Z"), Instant.parse("2026-10-01T08:15:00Z")
            ),
            new UserResponse(
                    3L, "worker", "Raktári Operátor", Role.WORKER, true,
                    Instant.parse("2026-10-01T08:30:00Z"), Instant.parse("2026-10-01T08:30:00Z")
            ),
            new UserResponse(
                    4L, "former.worker", "Korábbi Operátor", Role.WORKER, false,
                    Instant.parse("2026-09-15T09:00:00Z"), Instant.parse("2026-10-05T16:00:00Z")
            )
    ));

    private final AtomicLong nextId = new AtomicLong(5L);
    private final AtomicLong nextWarehouseId = new AtomicLong(3L);
    private final AtomicLong nextZoneId = new AtomicLong(5L);
    private final AtomicLong nextShelfId = new AtomicLong(7L);
    private final AtomicLong nextInventoryId = new AtomicLong(5L);
    private final AtomicLong nextAuditId = new AtomicLong(7L);
    private final AtomicLong nextUserId = new AtomicLong(5L);

    public DemoAdminViewFacade() {
        this(Clock.systemDefaultZone());
    }

    @Autowired
    public DemoAdminViewFacade(Clock clock) {
        this.clock = clock;
        LocalDate today = LocalDate.now(clock);
        this.inventoryItems = new CopyOnWriteArrayList<>(List.of(
                new InventoryViewDto(
                        1L, 1L, "SKU-1092", "Fékfolyadék DOT4 500ml", ZoneType.HAZARDOUS,
                        5L, "C-01-1", "Z-HAZ-C", 0, "LOT-DOT4-2026-01",
                        today.minusDays(12), 15, 0, InventoryStatus.STORED,
                        Instant.parse("2026-09-10T08:00:00Z")
                ),
                new InventoryViewDto(
                        2L, 2L, "SKU-2044", "Szintetikus Motorolaj 5W30 4L", ZoneType.NORMAL,
                        2L, "A-02-1", "Z-NORM-A", 1, "LOT-44",
                        today.plusDays(10), 40, 10, InventoryStatus.STORED,
                        Instant.parse("2026-10-05T10:30:00Z")
                ),
                new InventoryViewDto(
                        3L, 3L, "SKU-3011", "Hűtőfolyadék Koncentrátum -35C 1L", ZoneType.CHILLED,
                        3L, "B-01-1", "Z-CHILL-B", 0, "LOT-COOL-2026-03",
                        today.minusDays(3), 25, 5, InventoryStatus.STORED,
                        Instant.parse("2026-09-20T12:15:00Z")
                ),
                new InventoryViewDto(
                        4L, 2L, "SKU-2044", "Szintetikus Motorolaj 5W30 4L", ZoneType.NORMAL,
                        1L, "A-01-1", "Z-NORM-A", 2, "LOT-OIL-2027-01",
                        today.plusDays(180), 60, 0, InventoryStatus.STORED,
                        Instant.parse("2026-10-12T09:00:00Z")
                )
        ));
    }

    @Override
    public int getTotalProducts() {
        return products.size();
    }

    @Override
    public String getOccupancyRate() {
        return "78%";
    }

    @Override
    public int getCriticalStockCount() {
        return 5;
    }

    @Override
    public int getActiveTasksCount() {
        return 12;
    }

    @Override
    public List<ZoneLoadDto> getZoneLoads() {
        return zoneLoads;
    }

    @Override
    public List<StockAlertDto> getStockAlerts() {
        return stockAlerts;
    }

    @Override
    public String getCurrentUsername() {
        return "Adminisztrátor";
    }

    @Override
    public String getCurrentUserRole() {
        return "Diszpécser";
    }

    @Override
    public List<ProductResponse> getProducts(String query, ZoneType zoneType) {
        String cleanQuery = (query != null) ? query.trim().toLowerCase(Locale.ROOT) : "";
        return products.stream()
                .filter(p -> zoneType == null || p.requiredZoneType() == zoneType)
                .filter(p -> cleanQuery.isEmpty()
                        || p.sku().toLowerCase(Locale.ROOT).contains(cleanQuery)
                        || p.name().toLowerCase(Locale.ROOT).contains(cleanQuery)
                        || p.barcode().toLowerCase(Locale.ROOT).contains(cleanQuery))
                .toList();
    }

    @Override
    public ProductResponse getProductById(Long id) {
        return products.stream()
                .filter(p -> p.id().equals(id))
                .findFirst()
                .orElseThrow(() -> ResourceNotFoundException.of("Product", id));
    }

    @Override
    public ProductResponse createProduct(ProductRequest request) {
        Instant now = Instant.now(clock);
        ProductResponse newProduct = new ProductResponse(
                nextId.getAndIncrement(),
                request.sku(),
                request.barcode(),
                request.name(),
                request.description(),
                request.unitWeightKg(),
                request.unitVolumeM3(),
                request.requiresExpiry(),
                request.requiredZoneType(),
                request.minStockLevel(),
                request.active() != null ? request.active() : true,
                now,
                now
        );
        products.add(newProduct);
        return newProduct;
    }

    @Override
    public ProductResponse updateProduct(Long id, ProductRequest request) {
        for (int i = 0; i < products.size(); i++) {
            ProductResponse existing = products.get(i);
            if (existing.id().equals(id)) {
                ProductResponse updated = new ProductResponse(
                        id,
                        request.sku(),
                        request.barcode(),
                        request.name(),
                        request.description(),
                        request.unitWeightKg(),
                        request.unitVolumeM3(),
                        request.requiresExpiry(),
                        request.requiredZoneType(),
                        request.minStockLevel(),
                        request.active() != null ? request.active() : existing.active(),
                        existing.createdAt(),
                        Instant.now(clock)
                );
                products.set(i, updated);
                return updated;
            }
        }
        throw ResourceNotFoundException.of("Product", id);
    }

    @Override
    public List<WarehouseHierarchyDto> getWarehouseHierarchy() {
        return warehouses.stream()
                .map(warehouse -> new WarehouseHierarchyDto(
                        warehouse,
                        zones.stream()
                                .filter(zone -> zone.warehouseId().equals(warehouse.id()))
                                .map(zone -> new ZoneHierarchyDto(
                                        zone,
                                        shelves.stream()
                                                .filter(shelf -> shelf.zoneId().equals(zone.id()))
                                                .map(ShelfViewDto::from)
                                                .toList()
                                ))
                                .toList()
                ))
                .toList();
    }

    @Override
    public List<WarehouseResponse> getWarehouses() {
        return List.copyOf(warehouses);
    }

    @Override
    public WarehouseResponse getWarehouseById(Long id) {
        return warehouses.stream()
                .filter(w -> w.id().equals(id))
                .findFirst()
                .orElseThrow(() -> ResourceNotFoundException.of("Warehouse", id));
    }

    @Override
    public WarehouseResponse createWarehouse(WarehouseRequest request) {
        Instant now = Instant.now(clock);
        WarehouseResponse created = new WarehouseResponse(
                nextWarehouseId.getAndIncrement(),
                request.code(),
                request.name(),
                request.address(),
                request.active() != null ? request.active() : true,
                now,
                now
        );
        warehouses.add(created);
        return created;
    }

    @Override
    public WarehouseResponse updateWarehouse(Long id, WarehouseRequest request) {
        for (int i = 0; i < warehouses.size(); i++) {
            WarehouseResponse existing = warehouses.get(i);
            if (existing.id().equals(id)) {
                WarehouseResponse updated = new WarehouseResponse(
                        id,
                        request.code(),
                        request.name(),
                        request.address(),
                        request.active() != null ? request.active() : existing.active(),
                        existing.createdAt(),
                        Instant.now(clock)
                );
                warehouses.set(i, updated);
                return updated;
            }
        }
        throw ResourceNotFoundException.of("Warehouse", id);
    }

    @Override
    public WarehouseResponse toggleWarehouseActive(Long id) {
        for (int i = 0; i < warehouses.size(); i++) {
            WarehouseResponse existing = warehouses.get(i);
            if (existing.id().equals(id)) {
                WarehouseResponse updated = new WarehouseResponse(
                        existing.id(),
                        existing.code(),
                        existing.name(),
                        existing.address(),
                        !existing.active(),
                        existing.createdAt(),
                        Instant.now(clock)
                );
                warehouses.set(i, updated);
                return updated;
            }
        }
        throw ResourceNotFoundException.of("Warehouse", id);
    }

    @Override
    public List<ZoneResponse> getZones() {
        return List.copyOf(zones);
    }

    @Override
    public ZoneResponse getZoneById(Long id) {
        return zones.stream()
                .filter(z -> z.id().equals(id))
                .findFirst()
                .orElseThrow(() -> ResourceNotFoundException.of("Zone", id));
    }

    @Override
    public ZoneResponse createZone(ZoneRequest request) {
        getWarehouseById(request.warehouseId());
        Instant now = Instant.now(clock);
        ZoneResponse created = new ZoneResponse(
                nextZoneId.getAndIncrement(),
                request.warehouseId(),
                request.code(),
                request.name(),
                request.zoneType(),
                request.active() != null ? request.active() : true,
                now,
                now
        );
        zones.add(created);
        return created;
    }

    @Override
    public ZoneResponse updateZone(Long id, ZoneRequest request) {
        getWarehouseById(request.warehouseId());
        for (int i = 0; i < zones.size(); i++) {
            ZoneResponse existing = zones.get(i);
            if (existing.id().equals(id)) {
                ZoneResponse updated = new ZoneResponse(
                        id,
                        request.warehouseId(),
                        request.code(),
                        request.name(),
                        request.zoneType(),
                        request.active() != null ? request.active() : existing.active(),
                        existing.createdAt(),
                        Instant.now(clock)
                );
                zones.set(i, updated);
                return updated;
            }
        }
        throw ResourceNotFoundException.of("Zone", id);
    }

    @Override
    public ZoneResponse toggleZoneActive(Long id) {
        for (int i = 0; i < zones.size(); i++) {
            ZoneResponse existing = zones.get(i);
            if (existing.id().equals(id)) {
                ZoneResponse updated = new ZoneResponse(
                        existing.id(),
                        existing.warehouseId(),
                        existing.code(),
                        existing.name(),
                        existing.zoneType(),
                        !existing.active(),
                        existing.createdAt(),
                        Instant.now(clock)
                );
                zones.set(i, updated);
                return updated;
            }
        }
        throw ResourceNotFoundException.of("Zone", id);
    }

    @Override
    public List<ShelfResponse> getShelves() {
        return List.copyOf(shelves);
    }

    @Override
    public ShelfResponse getShelfById(Long id) {
        return shelves.stream()
                .filter(s -> s.id().equals(id))
                .findFirst()
                .orElseThrow(() -> ResourceNotFoundException.of("Shelf", id));
    }

    @Override
    public ShelfResponse createShelf(ShelfRequest request) {
        ZoneResponse zone = getZoneById(request.zoneId());
        Instant now = Instant.now(clock);
        ShelfResponse created = new ShelfResponse(
                nextShelfId.getAndIncrement(),
                zone.id(),
                zone.code(),
                request.code(),
                request.storageType(),
                request.maxTiers(),
                request.maxWeightKg(),
                request.maxVolumeM3(),
                BigDecimal.ZERO.setScale(3),
                BigDecimal.ZERO.setScale(6),
                request.active() != null ? request.active() : true,
                now,
                now
        );
        shelves.add(created);
        return created;
    }

    @Override
    public ShelfResponse updateShelf(Long id, ShelfRequest request) {
        ZoneResponse zone = getZoneById(request.zoneId());
        for (int i = 0; i < shelves.size(); i++) {
            ShelfResponse existing = shelves.get(i);
            if (existing.id().equals(id)) {
                if (request.maxWeightKg().compareTo(existing.currentWeightKg()) < 0
                        || request.maxVolumeM3().compareTo(existing.currentVolumeM3()) < 0) {
                    throw new IllegalArgumentException("A maximális kapacitás nem csökkenthető a jelenlegi terhelés alá.");
                }
                ShelfResponse updated = new ShelfResponse(
                        id,
                        zone.id(),
                        zone.code(),
                        request.code(),
                        request.storageType(),
                        request.maxTiers(),
                        request.maxWeightKg(),
                        request.maxVolumeM3(),
                        existing.currentWeightKg(),
                        existing.currentVolumeM3(),
                        request.active() != null ? request.active() : existing.active(),
                        existing.createdAt(),
                        Instant.now(clock)
                );
                shelves.set(i, updated);
                return updated;
            }
        }
        throw ResourceNotFoundException.of("Shelf", id);
    }

    @Override
    public ShelfResponse toggleShelfActive(Long id) {
        for (int i = 0; i < shelves.size(); i++) {
            ShelfResponse existing = shelves.get(i);
            if (existing.id().equals(id)) {
                ShelfResponse updated = new ShelfResponse(
                        existing.id(),
                        existing.zoneId(),
                        existing.zoneCode(),
                        existing.code(),
                        existing.storageType(),
                        existing.maxTiers(),
                        existing.maxWeightKg(),
                        existing.maxVolumeM3(),
                        existing.currentWeightKg(),
                        existing.currentVolumeM3(),
                        !existing.active(),
                        existing.createdAt(),
                        Instant.now(clock)
                );
                shelves.set(i, updated);
                return updated;
            }
        }
        throw ResourceNotFoundException.of("Shelf", id);
    }

    @Override
    public List<InventoryViewDto> getInventoryItems(String query, Long shelfId, ZoneType zoneType) {
        String cleanQuery = (query != null) ? query.trim().toLowerCase(Locale.ROOT) : "";
        return inventoryItems.stream()
                .filter(item -> shelfId == null || item.shelfId().equals(shelfId))
                .filter(item -> zoneType == null || item.requiredZoneType() == zoneType)
                .filter(item -> cleanQuery.isEmpty()
                        || item.productSku().toLowerCase(Locale.ROOT).contains(cleanQuery)
                        || item.productName().toLowerCase(Locale.ROOT).contains(cleanQuery)
                        || item.batchNumber().toLowerCase(Locale.ROOT).contains(cleanQuery)
                        || item.shelfCode().toLowerCase(Locale.ROOT).contains(cleanQuery))
                .sorted(Comparator
                        .comparing(InventoryViewDto::expirationDate, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(InventoryViewDto::id))
                .toList();
    }

    @Override
    public List<ShelfSuggestionResponse> suggestShelves(Long productId, int quantity) {
        if (productId == null || quantity <= 0) {
            return List.of();
        }
        ProductResponse product = getProductById(productId);
        BigDecimal requiredWeight = product.unitWeightKg().multiply(BigDecimal.valueOf(quantity));
        BigDecimal requiredVolume = product.unitVolumeM3().multiply(BigDecimal.valueOf(quantity));

        return shelves.stream()
                .filter(ShelfResponse::active)
                .map(shelf -> {
                    ZoneResponse zone = getZoneById(shelf.zoneId());
                    if (!zone.active() || zone.zoneType() != product.requiredZoneType()) {
                        return null;
                    }
                    BigDecimal freeWeight = shelf.maxWeightKg().subtract(shelf.currentWeightKg());
                    BigDecimal freeVolume = shelf.maxVolumeM3().subtract(shelf.currentVolumeM3());
                    if (freeWeight.compareTo(requiredWeight) < 0 || freeVolume.compareTo(requiredVolume) < 0) {
                        return null;
                    }
                    return new ShelfSuggestionResponse(
                            shelf.id(),
                            shelf.code(),
                            zone.zoneType(),
                            freeWeight,
                            freeVolume
                    );
                })
                .filter(s -> s != null)
                .sorted(Comparator
                        .comparing(ShelfSuggestionResponse::freeWeightKg)
                        .thenComparing(ShelfSuggestionResponse::freeVolumeM3)
                        .thenComparing(ShelfSuggestionResponse::shelfCode))
                .toList();
    }

    @Override
    public InboundResponse registerInbound(InboundRequest request) {
        ProductResponse product = getProductById(request.productId());
        if (!product.active()) {
            throw new IllegalArgumentException("Inaktív termék nem vételezhető be: " + product.sku());
        }
        ShelfResponse shelf = getShelfById(request.shelfId());
        if (!shelf.active()) {
            throw new IllegalArgumentException("Inaktív polcra nem vételezhető be készlet: " + shelf.code());
        }
        ZoneResponse zone = getZoneById(shelf.zoneId());
        if (!zone.active()) {
            throw new IllegalArgumentException("Inaktív zónába nem vételezhető be készlet: " + zone.code());
        }
        if (zone.zoneType() != product.requiredZoneType()) {
            throw new IllegalArgumentException(
                    "Zónaeltérés: a termék " + product.requiredZoneType()
                            + " zónát igényel, de a választott polc " + zone.zoneType() + " zónában van."
            );
        }

        int tierLevel = request.tierLevel() != null ? request.tierLevel() : ValidationConstants.DEFAULT_TIER_LEVEL;
        if (tierLevel < 0 || tierLevel >= shelf.maxTiers()) {
            throw new IllegalArgumentException(
                    "Érvénytelen polcszint (" + tierLevel + "). Engedélyezett tartomány: 0 – " + (shelf.maxTiers() - 1) + "."
            );
        }

        if (product.requiresExpiry() && request.expirationDate() == null) {
            throw new IllegalArgumentException("Ehhez a termékhez kötelező a lejárati dátum megadása.");
        }

        BigDecimal addedWeight = product.unitWeightKg().multiply(BigDecimal.valueOf(request.quantity()));
        BigDecimal addedVolume = product.unitVolumeM3().multiply(BigDecimal.valueOf(request.quantity()));
        BigDecimal newWeight = shelf.currentWeightKg().add(addedWeight);
        BigDecimal newVolume = shelf.currentVolumeM3().add(addedVolume);

        if (newWeight.compareTo(shelf.maxWeightKg()) > 0 || newVolume.compareTo(shelf.maxVolumeM3()) > 0) {
            throw new IllegalArgumentException("A választott polc súly- vagy térfogatkapacitása nem elegendő.");
        }

        Instant now = Instant.now(clock);
        updateShelfLoad(shelf.id(), newWeight, newVolume, now);

        String trimmedBatch = request.batchNumber().trim();
        for (int i = 0; i < inventoryItems.size(); i++) {
            InventoryViewDto existing = inventoryItems.get(i);
            if (existing.shelfId().equals(shelf.id())
                    && existing.productId().equals(product.id())
                    && existing.tierLevel() == tierLevel
                    && existing.batchNumber().equalsIgnoreCase(trimmedBatch)) {
                InventoryViewDto merged = new InventoryViewDto(
                        existing.id(),
                        existing.productId(),
                        existing.productSku(),
                        existing.productName(),
                        existing.requiredZoneType(),
                        existing.shelfId(),
                        existing.shelfCode(),
                        existing.zoneCode(),
                        existing.tierLevel(),
                        existing.batchNumber(),
                        request.expirationDate() != null ? request.expirationDate() : existing.expirationDate(),
                        existing.quantity() + request.quantity(),
                        existing.reservedQuantity(),
                        InventoryStatus.STORED,
                        existing.receivedAt()
                );
                inventoryItems.set(i, merged);
                recordInboundAudit(merged, request.quantity(), now);
                return toInboundResponse(merged, newWeight, newVolume, now);
            }
        }

        InventoryViewDto created = new InventoryViewDto(
                nextInventoryId.getAndIncrement(),
                product.id(),
                product.sku(),
                product.name(),
                product.requiredZoneType(),
                shelf.id(),
                shelf.code(),
                zone.code(),
                tierLevel,
                trimmedBatch,
                request.expirationDate(),
                request.quantity(),
                0,
                InventoryStatus.STORED,
                now
        );
        inventoryItems.add(created);
        recordInboundAudit(created, request.quantity(), now);
        return toInboundResponse(created, newWeight, newVolume, now);
    }

    @Override
    public List<InventoryViewDto> getExpiredInventoryItems() {
        LocalDate today = LocalDate.now(clock);
        return inventoryItems.stream()
                .filter(item -> item.quantity() > 0 && item.isExpired(today))
                .sorted(Comparator.comparing(InventoryViewDto::expirationDate).thenComparing(InventoryViewDto::id))
                .toList();
    }

    @Override
    public List<AuditLogResponse> getScrapHistory() {
        return getAuditLogs(MovementType.SCRAP, null, null, null);
    }

    @Override
    public AuditLogResponse scrapInventory(ScrapRequest request) {
        if (request.reason() == null || request.reason().trim().isEmpty()) {
            throw new IllegalArgumentException("A selejtezés indoklása kötelező.");
        }
        for (int i = 0; i < inventoryItems.size(); i++) {
            InventoryViewDto existing = inventoryItems.get(i);
            if (existing.id().equals(request.inventoryId())) {
                int available = existing.getAvailableQuantity();
                if (request.quantity() <= 0) {
                    throw new IllegalArgumentException("A selejtezendő mennyiségnek pozitívnak kell lennie.");
                }
                if (request.quantity() > available) {
                    throw new IllegalArgumentException(
                            "A selejtezendő mennyiség (" + request.quantity()
                                    + " db) meghaladja a nem lefoglalt elérhető készletet (" + available + " db)."
                    );
                }

                int remainingQuantity = existing.quantity() - request.quantity();
                InventoryStatus newStatus = remainingQuantity == 0 ? InventoryStatus.DEPLETED : existing.status();
                InventoryViewDto updated = new InventoryViewDto(
                        existing.id(),
                        existing.productId(),
                        existing.productSku(),
                        existing.productName(),
                        existing.requiredZoneType(),
                        existing.shelfId(),
                        existing.shelfCode(),
                        existing.zoneCode(),
                        existing.tierLevel(),
                        existing.batchNumber(),
                        existing.expirationDate(),
                        remainingQuantity,
                        existing.reservedQuantity(),
                        newStatus,
                        existing.receivedAt()
                );
                inventoryItems.set(i, updated);

                ProductResponse product = getProductById(existing.productId());
                ShelfResponse shelf = getShelfById(existing.shelfId());
                BigDecimal removedWeight = product.unitWeightKg().multiply(BigDecimal.valueOf(request.quantity()));
                BigDecimal removedVolume = product.unitVolumeM3().multiply(BigDecimal.valueOf(request.quantity()));
                BigDecimal newWeight = shelf.currentWeightKg().subtract(removedWeight).max(ValidationConstants.ZERO_WEIGHT);
                BigDecimal newVolume = shelf.currentVolumeM3().subtract(removedVolume).max(ValidationConstants.ZERO_VOLUME);

                Instant now = Instant.now(clock);
                updateShelfLoad(shelf.id(), newWeight, newVolume, now);

                AuditLogResponse entry = new AuditLogResponse(
                        nextAuditId.getAndIncrement(),
                        MovementType.SCRAP,
                        existing.productId(),
                        existing.productSku(),
                        existing.productName(),
                        existing.id(),
                        existing.shelfId(),
                        existing.shelfCode(),
                        existing.tierLevel(),
                        null,
                        null,
                        null,
                        request.quantity(),
                        request.reason().trim(),
                        null,
                        1L,
                        getCurrentUsername(),
                        now
                );
                auditLogs.add(entry);
                return entry;
            }
        }
        throw ResourceNotFoundException.of("InventoryItem", request.inventoryId());
    }

    @Override
    public List<AuditLogResponse> getAuditLogs(
            MovementType movementType,
            String sku,
            LocalDate fromDate,
            LocalDate toDate) {
        String cleanSku = (sku != null) ? sku.trim().toLowerCase(Locale.ROOT) : "";
        Instant fromInstant = (fromDate != null) ? fromDate.atStartOfDay(clock.getZone()).toInstant() : null;
        Instant toExclusive = (toDate != null) ? toDate.plusDays(1).atStartOfDay(clock.getZone()).toInstant() : null;

        return auditLogs.stream()
                .filter(entry -> movementType == null || entry.movementType() == movementType)
                .filter(entry -> cleanSku.isEmpty()
                        || entry.productSku().toLowerCase(Locale.ROOT).contains(cleanSku)
                        || entry.productName().toLowerCase(Locale.ROOT).contains(cleanSku))
                .filter(entry -> fromInstant == null || !entry.createdAt().isBefore(fromInstant))
                .filter(entry -> toExclusive == null || entry.createdAt().isBefore(toExclusive))
                .sorted(Comparator.comparing(AuditLogResponse::createdAt).reversed()
                        .thenComparing(Comparator.comparing(AuditLogResponse::id).reversed()))
                .toList();
    }

    @Override
    public List<UserResponse> getUsers() {
        return List.copyOf(users);
    }

    @Override
    public UserResponse createUser(UserCreateRequest request) {
        String trimmedUsername = request.username().trim();
        boolean duplicate = users.stream()
                .anyMatch(existing -> existing.username().equalsIgnoreCase(trimmedUsername));
        if (duplicate) {
            throw new IllegalArgumentException("A felhasználónév már foglalt: " + trimmedUsername);
        }
        Instant now = Instant.now(clock);
        UserResponse created = new UserResponse(
                nextUserId.getAndIncrement(),
                trimmedUsername,
                request.fullName().trim(),
                request.role(),
                request.active() != null ? request.active() : true,
                now,
                now
        );
        users.add(created);
        return created;
    }

    @Override
    public UserResponse toggleUserActive(Long id) {
        for (int i = 0; i < users.size(); i++) {
            UserResponse existing = users.get(i);
            if (existing.id().equals(id)) {
                UserResponse updated = new UserResponse(
                        existing.id(),
                        existing.username(),
                        existing.fullName(),
                        existing.role(),
                        !existing.active(),
                        existing.createdAt(),
                        Instant.now(clock)
                );
                users.set(i, updated);
                return updated;
            }
        }
        throw ResourceNotFoundException.of("User", id);
    }

    private void recordInboundAudit(InventoryViewDto item, int addedQuantity, Instant now) {
        auditLogs.add(new AuditLogResponse(
                nextAuditId.getAndIncrement(),
                MovementType.INBOUND,
                item.productId(),
                item.productSku(),
                item.productName(),
                item.id(),
                null,
                null,
                null,
                item.shelfId(),
                item.shelfCode(),
                item.tierLevel(),
                addedQuantity,
                "Bevételezés (" + item.batchNumber() + ")",
                null,
                1L,
                getCurrentUsername(),
                now
        ));
    }

    private void updateShelfLoad(Long shelfId, BigDecimal newWeight, BigDecimal newVolume, Instant now) {
        for (int i = 0; i < shelves.size(); i++) {
            ShelfResponse existing = shelves.get(i);
            if (existing.id().equals(shelfId)) {
                shelves.set(i, new ShelfResponse(
                        existing.id(),
                        existing.zoneId(),
                        existing.zoneCode(),
                        existing.code(),
                        existing.storageType(),
                        existing.maxTiers(),
                        existing.maxWeightKg(),
                        existing.maxVolumeM3(),
                        newWeight,
                        newVolume,
                        existing.active(),
                        existing.createdAt(),
                        now
                ));
                return;
            }
        }
    }

    private InboundResponse toInboundResponse(
            InventoryViewDto item,
            BigDecimal currentShelfWeightKg,
            BigDecimal currentShelfVolumeM3,
            Instant timestamp) {
        return new InboundResponse(
                item.id(),
                item.productId(),
                item.productSku(),
                item.productName(),
                item.shelfId(),
                item.shelfCode(),
                item.tierLevel(),
                item.batchNumber(),
                item.expirationDate(),
                item.quantity(),
                currentShelfWeightKg,
                currentShelfVolumeM3,
                item.status(),
                timestamp
        );
    }
}

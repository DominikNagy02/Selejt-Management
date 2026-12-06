package hu.unideb.inf.backend.service.facade;

import hu.unideb.inf.backend.service.facade.dto.ShelfViewDto;
import hu.unideb.inf.backend.service.facade.dto.StockAlertDto;
import hu.unideb.inf.backend.service.facade.dto.WarehouseHierarchyDto;
import hu.unideb.inf.backend.service.facade.dto.ZoneHierarchyDto;
import hu.unideb.inf.backend.service.facade.dto.ZoneLoadDto;
import hu.unideb.inf.core.dto.ProductRequest;
import hu.unideb.inf.core.dto.ProductResponse;
import hu.unideb.inf.core.dto.ShelfRequest;
import hu.unideb.inf.core.dto.ShelfResponse;
import hu.unideb.inf.core.dto.WarehouseRequest;
import hu.unideb.inf.core.dto.WarehouseResponse;
import hu.unideb.inf.core.dto.ZoneRequest;
import hu.unideb.inf.core.dto.ZoneResponse;
import hu.unideb.inf.core.enums.StorageType;
import hu.unideb.inf.core.enums.ZoneType;
import hu.unideb.inf.core.exception.ResourceNotFoundException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class DemoAdminViewFacade implements AdminViewFacade {

    private final List<ZoneLoadDto> zoneLoads = List.of(
            new ZoneLoadDto("A-Zóna (Száraz raktár - Normál)", 4500, 6000, 75, false, "bg-primary", "text-muted"),
            new ZoneLoadDto("B-Zóna (Hűtött raktár)", 1920, 2000, 96, true, "bg-danger", "text-danger fw-bold"),
            new ZoneLoadDto("C-Zóna (Veszélyes anyagok)", 320, 1500, 21, false, "bg-success", "text-muted")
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

    private final AtomicLong nextId = new AtomicLong(5L);
    private final AtomicLong nextWarehouseId = new AtomicLong(3L);
    private final AtomicLong nextZoneId = new AtomicLong(5L);
    private final AtomicLong nextShelfId = new AtomicLong(7L);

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
        Instant now = Instant.now();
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
                        Instant.now()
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
        Instant now = Instant.now();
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
                        Instant.now()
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
                        Instant.now()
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
        Instant now = Instant.now();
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
                        Instant.now()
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
                        Instant.now()
                );
                zones.set(i, updated);
                return updated;
            }
        }
        throw ResourceNotFoundException.of("Zone", id);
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
        Instant now = Instant.now();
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
                        Instant.now()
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
                        Instant.now()
                );
                shelves.set(i, updated);
                return updated;
            }
        }
        throw ResourceNotFoundException.of("Shelf", id);
    }
}

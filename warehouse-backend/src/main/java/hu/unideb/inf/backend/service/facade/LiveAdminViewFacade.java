package hu.unideb.inf.backend.service.facade;

import hu.unideb.inf.backend.model.entity.InventoryItemEntity;
import hu.unideb.inf.backend.model.entity.LotEntity;
import hu.unideb.inf.backend.model.entity.ProductEntity;
import hu.unideb.inf.backend.model.entity.ShelfEntity;
import hu.unideb.inf.backend.model.entity.UserEntity;
import hu.unideb.inf.backend.repository.InventoryItemRepository;
import hu.unideb.inf.backend.repository.ProductRepository;
import hu.unideb.inf.backend.repository.TaskRepository;
import hu.unideb.inf.backend.repository.UserRepository;
import hu.unideb.inf.backend.service.UserService;
import hu.unideb.inf.backend.service.audit.AuditService;
import hu.unideb.inf.backend.service.facade.dto.InventoryViewDto;
import hu.unideb.inf.backend.service.facade.dto.ShelfViewDto;
import hu.unideb.inf.backend.service.facade.dto.StockAlertDto;
import hu.unideb.inf.backend.service.facade.dto.WarehouseHierarchyDto;
import hu.unideb.inf.backend.service.facade.dto.ZoneHierarchyDto;
import hu.unideb.inf.backend.service.facade.dto.ZoneLoadDto;
import hu.unideb.inf.backend.service.inventory.InventoryService;
import hu.unideb.inf.backend.service.masterdata.ProductService;
import hu.unideb.inf.backend.service.masterdata.ShelfService;
import hu.unideb.inf.backend.service.masterdata.WarehouseService;
import hu.unideb.inf.backend.service.masterdata.ZoneService;
import hu.unideb.inf.backend.service.report.ReportService;
import hu.unideb.inf.backend.service.suggestion.ShelfSuggestionService;
import hu.unideb.inf.core.dto.AuditLogResponse;
import hu.unideb.inf.core.dto.InboundRequest;
import hu.unideb.inf.core.dto.InboundResponse;
import hu.unideb.inf.core.dto.InventorySummaryItemDto;
import hu.unideb.inf.core.dto.ProductRequest;
import hu.unideb.inf.core.dto.ProductResponse;
import hu.unideb.inf.core.dto.ScrapRequest;
import hu.unideb.inf.core.dto.ShelfRequest;
import hu.unideb.inf.core.dto.ShelfResponse;
import hu.unideb.inf.core.dto.ShelfSuggestionResponse;
import hu.unideb.inf.core.dto.UserCreateRequest;
import hu.unideb.inf.core.dto.UserResponse;
import hu.unideb.inf.core.dto.UserUpdateRequest;
import hu.unideb.inf.core.dto.WarehouseRequest;
import hu.unideb.inf.core.dto.WarehouseResponse;
import hu.unideb.inf.core.dto.ZoneRequest;
import hu.unideb.inf.core.dto.ZoneResponse;
import hu.unideb.inf.core.enums.InventoryStatus;
import hu.unideb.inf.core.enums.MovementType;
import hu.unideb.inf.core.enums.Role;
import hu.unideb.inf.core.enums.TaskStatus;
import hu.unideb.inf.core.enums.ZoneType;
import org.springframework.context.annotation.Primary;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@Primary
@Transactional(readOnly = true)
public class LiveAdminViewFacade implements AdminViewFacade {

    private static final String ANONYMOUS_USER = "anonymousUser";

    private final ProductService productService;
    private final WarehouseService warehouseService;
    private final ZoneService zoneService;
    private final ShelfService shelfService;
    private final InventoryService inventoryService;
    private final ShelfSuggestionService shelfSuggestionService;
    private final AuditService auditService;
    private final ReportService reportService;
    private final UserService userService;
    private final InventoryItemRepository inventoryItemRepository;
    private final ProductRepository productRepository;
    private final TaskRepository taskRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    public LiveAdminViewFacade(
            ProductService productService,
            WarehouseService warehouseService,
            ZoneService zoneService,
            ShelfService shelfService,
            InventoryService inventoryService,
            ShelfSuggestionService shelfSuggestionService,
            AuditService auditService,
            ReportService reportService,
            UserService userService,
            InventoryItemRepository inventoryItemRepository,
            ProductRepository productRepository,
            TaskRepository taskRepository,
            UserRepository userRepository,
            Clock clock
    ) {
        this.productService = Objects.requireNonNull(productService, "productService must not be null");
        this.warehouseService = Objects.requireNonNull(warehouseService, "warehouseService must not be null");
        this.zoneService = Objects.requireNonNull(zoneService, "zoneService must not be null");
        this.shelfService = Objects.requireNonNull(shelfService, "shelfService must not be null");
        this.inventoryService = Objects.requireNonNull(inventoryService, "inventoryService must not be null");
        this.shelfSuggestionService = Objects.requireNonNull(
                shelfSuggestionService,
                "shelfSuggestionService must not be null"
        );
        this.auditService = Objects.requireNonNull(auditService, "auditService must not be null");
        this.reportService = Objects.requireNonNull(reportService, "reportService must not be null");
        this.userService = Objects.requireNonNull(userService, "userService must not be null");
        this.inventoryItemRepository = Objects.requireNonNull(
                inventoryItemRepository,
                "inventoryItemRepository must not be null"
        );
        this.productRepository = Objects.requireNonNull(productRepository, "productRepository must not be null");
        this.taskRepository = Objects.requireNonNull(taskRepository, "taskRepository must not be null");
        this.userRepository = Objects.requireNonNull(userRepository, "userRepository must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    @Override
    public int getTotalProducts() {
        return Math.toIntExact(productRepository.countByActiveTrue());
    }

    @Override
    public String getOccupancyRate() {
        List<ShelfResponse> activeShelves = shelfService.findAll(null, null, true, Pageable.unpaged()).content();
        BigDecimal totalCurrent = BigDecimal.ZERO;
        BigDecimal totalMax = BigDecimal.ZERO;
        for (ShelfResponse shelf : activeShelves) {
            if (shelf.currentWeightKg() != null) {
                totalCurrent = totalCurrent.add(shelf.currentWeightKg());
            }
            if (shelf.maxWeightKg() != null) {
                totalMax = totalMax.add(shelf.maxWeightKg());
            }
        }
        return computePercentage(totalCurrent, totalMax) + "%";
    }

    @Override
    public int getCriticalStockCount() {
        return reportService.inventorySummary(null, null, true).size();
    }

    @Override
    public int getActiveTasksCount() {
        return Math.toIntExact(taskRepository.countByStatusIn(List.of(TaskStatus.PENDING, TaskStatus.IN_PROGRESS)));
    }

    @Override
    public List<ZoneLoadDto> getZoneLoads() {
        List<ZoneResponse> activeZones = zoneService.findAll(null, null, true, Pageable.unpaged()).content();
        Map<Long, List<ShelfResponse>> shelvesByZone = shelfService.findAll(null, null, true, Pageable.unpaged())
                .content()
                .stream()
                .collect(Collectors.groupingBy(ShelfResponse::zoneId));

        List<ZoneLoadDto> result = new ArrayList<>();
        for (ZoneResponse zone : activeZones) {
            List<ShelfResponse> zoneShelves = shelvesByZone.getOrDefault(zone.id(), List.of());
            BigDecimal currentWeight = BigDecimal.ZERO;
            BigDecimal maxWeight = BigDecimal.ZERO;
            for (ShelfResponse shelf : zoneShelves) {
                if (shelf.currentWeightKg() != null) {
                    currentWeight = currentWeight.add(shelf.currentWeightKg());
                }
                if (shelf.maxWeightKg() != null) {
                    maxWeight = maxWeight.add(shelf.maxWeightKg());
                }
            }
            int percentage = computePercentage(currentWeight, maxWeight);
            boolean critical = percentage > 90;
            String barClass = critical ? "bg-danger" : (percentage >= 70 ? "bg-primary" : "bg-success");
            String textClass = critical ? "text-danger fw-bold" : "text-muted";
            result.add(new ZoneLoadDto(
                    zone.name() + " (" + zone.code() + ")",
                    currentWeight,
                    maxWeight,
                    percentage,
                    critical,
                    barClass,
                    textClass
            ));
        }
        return result;
    }

    @Override
    public List<StockAlertDto> getStockAlerts() {
        List<StockAlertDto> alerts = new ArrayList<>();

        for (InventorySummaryItemDto low : reportService.inventorySummary(null, null, true)) {
            alerts.add(new StockAlertDto(
                    low.productName() + " (" + low.productSku() + ")",
                    "Készlet: " + low.totalQuantity() + " db (Min: " + low.minStockLevel() + " db)",
                    "danger",
                    null,
                    "Bevételezés"
            ));
        }

        LocalDate today = LocalDate.now(clock);
        for (InventoryViewDto item : getInventoryItems(null, null, null)) {
            if (item.getAvailableQuantity() <= 0) {
                continue;
            }
            if (item.isExpired(today)) {
                alerts.add(new StockAlertDto(
                        item.productName() + " (" + item.batchNumber() + ")",
                        "Lejárt: " + item.expirationDate(),
                        "danger",
                        "Polc: " + item.shelfCode(),
                        "Selejtezés"
                ));
            } else if (item.isExpiringSoon(today)) {
                long daysLeft = ChronoUnit.DAYS.between(today, item.expirationDate());
                alerts.add(new StockAlertDto(
                        item.productName() + " (" + item.batchNumber() + ")",
                        "Lejár: " + daysLeft + " napon belül",
                        "warning",
                        "Polc: " + item.shelfCode(),
                        null
                ));
            }
        }
        return alerts;
    }

    @Override
    public String getCurrentUsername() {
        return resolveCurrentUser()
                .map(UserEntity::getFullName)
                .orElseGet(() -> resolveAuthenticatedName().orElse("Vendég"));
    }

    @Override
    public String getCurrentUserRole() {
        Optional<UserEntity> currentUser = resolveCurrentUser();
        if (currentUser.isPresent()) {
            return formatRoleLabel(currentUser.get().getRole());
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getAuthorities() != null) {
            for (GrantedAuthority authority : auth.getAuthorities()) {
                String value = authority.getAuthority();
                if ("ROLE_ADMIN".equals(value)) {
                    return formatRoleLabel(Role.ADMIN);
                }
                if ("ROLE_DISPATCHER".equals(value)) {
                    return formatRoleLabel(Role.DISPATCHER);
                }
                if ("ROLE_WORKER".equals(value)) {
                    return formatRoleLabel(Role.WORKER);
                }
            }
        }
        return "Felhasználó";
    }

    @Override
    public List<ProductResponse> getProducts(String query, ZoneType zoneType) {
        return productService.findAll(query, zoneType, null, Pageable.unpaged()).content();
    }

    @Override
    public ProductResponse getProductById(Long id) {
        return productService.findById(id);
    }

    @Override
    @Transactional
    public ProductResponse createProduct(ProductRequest request) {
        return productService.create(request);
    }

    @Override
    @Transactional
    public ProductResponse updateProduct(Long id, ProductRequest request) {
        return productService.update(id, request);
    }

    @Override
    public List<WarehouseHierarchyDto> getWarehouseHierarchy() {
        List<WarehouseResponse> warehouses = getWarehouses();
        Map<Long, List<ZoneResponse>> zonesByWarehouse = getZones().stream()
                .collect(Collectors.groupingBy(ZoneResponse::warehouseId));
        Map<Long, List<ShelfViewDto>> shelvesByZone = getShelves().stream()
                .collect(Collectors.groupingBy(
                        ShelfResponse::zoneId,
                        Collectors.mapping(ShelfViewDto::from, Collectors.toList())
                ));

        return warehouses.stream()
                .map(warehouse -> {
                    List<ZoneHierarchyDto> zoneHierarchy = zonesByWarehouse
                            .getOrDefault(warehouse.id(), List.of())
                            .stream()
                            .map(zone -> new ZoneHierarchyDto(
                                    zone,
                                    shelvesByZone.getOrDefault(zone.id(), List.of())
                            ))
                            .toList();
                    return new WarehouseHierarchyDto(warehouse, zoneHierarchy);
                })
                .toList();
    }

    @Override
    public List<WarehouseResponse> getWarehouses() {
        return warehouseService.findAll(null, Pageable.unpaged()).content();
    }

    @Override
    public WarehouseResponse getWarehouseById(Long id) {
        return warehouseService.findById(id);
    }

    @Override
    @Transactional
    public WarehouseResponse createWarehouse(WarehouseRequest request) {
        return warehouseService.create(request);
    }

    @Override
    @Transactional
    public WarehouseResponse updateWarehouse(Long id, WarehouseRequest request) {
        return warehouseService.update(id, request);
    }

    @Override
    @Transactional
    public WarehouseResponse toggleWarehouseActive(Long id) {
        WarehouseResponse existing = warehouseService.findById(id);
        if (existing.active()) {
            return warehouseService.deactivate(id);
        }
        return warehouseService.update(id, new WarehouseRequest(
                existing.code(),
                existing.name(),
                existing.address(),
                true
        ));
    }

    @Override
    public List<ZoneResponse> getZones() {
        return zoneService.findAll(null, null, null, Pageable.unpaged()).content();
    }

    @Override
    public ZoneResponse getZoneById(Long id) {
        return zoneService.findById(id);
    }

    @Override
    @Transactional
    public ZoneResponse createZone(ZoneRequest request) {
        return zoneService.create(request);
    }

    @Override
    @Transactional
    public ZoneResponse updateZone(Long id, ZoneRequest request) {
        return zoneService.update(id, request);
    }

    @Override
    @Transactional
    public ZoneResponse toggleZoneActive(Long id) {
        ZoneResponse existing = zoneService.findById(id);
        if (existing.active()) {
            return zoneService.deactivate(id);
        }
        return zoneService.update(id, new ZoneRequest(
                existing.warehouseId(),
                existing.code(),
                existing.name(),
                existing.zoneType(),
                true
        ));
    }

    @Override
    public List<ShelfResponse> getShelves() {
        return shelfService.findAll(null, null, null, Pageable.unpaged()).content();
    }

    @Override
    public ShelfResponse getShelfById(Long id) {
        return shelfService.findById(id);
    }

    @Override
    @Transactional
    public ShelfResponse createShelf(ShelfRequest request) {
        return shelfService.create(request);
    }

    @Override
    @Transactional
    public ShelfResponse updateShelf(Long id, ShelfRequest request) {
        return shelfService.update(id, request);
    }

    @Override
    @Transactional
    public ShelfResponse toggleShelfActive(Long id) {
        ShelfResponse existing = shelfService.findById(id);
        if (existing.active()) {
            return shelfService.deactivate(id);
        }
        return shelfService.update(id, new ShelfRequest(
                existing.zoneId(),
                existing.code(),
                existing.storageType(),
                existing.maxTiers(),
                existing.maxWeightKg(),
                existing.maxVolumeM3(),
                true
        ));
    }

    @Override
    public List<InventoryViewDto> getInventoryItems(String query, Long shelfId, ZoneType zoneType) {
        List<InventoryItemEntity> candidates = (shelfId != null)
                ? inventoryItemRepository.findByShelfIdWithDetails(shelfId)
                : inventoryItemRepository.findAllWithDetails();

        String normalizedQuery = normalizeText(query);
        return candidates.stream()
                .filter(item -> item.getQuantity() > 0 && item.getStatus() != InventoryStatus.DEPLETED)
                .map(this::toInventoryViewDto)
                .filter(dto -> zoneType == null || dto.requiredZoneType() == zoneType)
                .filter(dto -> matchesInventoryQuery(dto, normalizedQuery))
                .sorted(Comparator.comparing(
                        InventoryViewDto::receivedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())
                ).thenComparing(InventoryViewDto::id, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    @Override
    public List<ShelfSuggestionResponse> suggestShelves(Long productId, int quantity) {
        if (productId == null || quantity <= 0) {
            return List.of();
        }
        return shelfSuggestionService.suggest(productId, quantity, null, null);
    }

    @Override
    @Transactional
    public InboundResponse registerInbound(InboundRequest request) {
        return inventoryService.receive(request, requireCurrentUserId());
    }

    @Override
    public List<InventoryViewDto> getExpiredInventoryItems() {
        LocalDate today = LocalDate.now(clock);
        return getInventoryItems(null, null, null).stream()
                .filter(item -> item.getAvailableQuantity() > 0 && item.isExpired(today))
                .toList();
    }

    @Override
    public List<AuditLogResponse> getScrapHistory() {
        return auditService.findMovements(
                MovementType.SCRAP,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                Pageable.unpaged()
        ).content();
    }

    @Override
    @Transactional
    public AuditLogResponse scrapInventory(ScrapRequest request) {
        Long actorId = requireCurrentUserId();
        InboundResponse scrapped = inventoryService.scrap(request, actorId);
        List<AuditLogResponse> recent = auditService.findMovements(
                MovementType.SCRAP,
                scrapped.productId(),
                null,
                scrapped.shelfId(),
                null,
                null,
                null,
                null,
                PageRequest.of(0, 1)
        ).content();
        if (!recent.isEmpty()) {
            return recent.get(0);
        }
        return new AuditLogResponse(
                null,
                MovementType.SCRAP,
                scrapped.productId(),
                scrapped.productSku(),
                scrapped.productName(),
                scrapped.inventoryItemId(),
                scrapped.shelfId(),
                scrapped.shelfCode(),
                scrapped.tierLevel(),
                null,
                null,
                null,
                request.quantity(),
                request.reason(),
                null,
                actorId,
                resolveAuthenticatedName().orElse(null),
                Instant.now(clock)
        );
    }

    @Override
    public List<AuditLogResponse> getAuditLogs(
            MovementType movementType,
            String sku,
            LocalDate fromDate,
            LocalDate toDate
    ) {
        Instant from = fromDate != null ? fromDate.atStartOfDay(clock.getZone()).toInstant() : null;
        Instant to = toDate != null
                ? toDate.plusDays(1).atStartOfDay(clock.getZone()).minusNanos(1).toInstant()
                : null;
        String normalizedSku = normalizeText(sku);

        return auditService.findMovements(
                        movementType,
                        null,
                        null,
                        null,
                        null,
                        null,
                        from,
                        to,
                        Pageable.unpaged()
                ).content()
                .stream()
                .filter(entry -> normalizedSku == null
                        || (entry.productSku() != null
                        && entry.productSku().toLowerCase(Locale.ROOT).contains(normalizedSku)))
                .toList();
    }

    @Override
    public List<UserResponse> getUsers() {
        return userService.getUsers(null, null, Pageable.unpaged()).content();
    }

    @Override
    @Transactional
    public UserResponse createUser(UserCreateRequest request) {
        return userService.createUser(request);
    }

    @Override
    @Transactional
    public UserResponse toggleUserActive(Long id) {
        UserResponse existing = userService.getUserById(id);
        return userService.updateUser(id, new UserUpdateRequest(
                existing.fullName(),
                null,
                existing.role(),
                !existing.active()
        ));
    }

    private InventoryViewDto toInventoryViewDto(InventoryItemEntity item) {
        LotEntity lot = item.getLot();
        ProductEntity product = lot.getProduct();
        ShelfEntity shelf = item.getShelf();
        return new InventoryViewDto(
                item.getId(),
                product.getId(),
                product.getSku(),
                product.getName(),
                product.getRequiredZoneType(),
                shelf.getId(),
                shelf.getCode(),
                shelf.getZone().getCode(),
                item.getTierLevel(),
                lot.getLotNumber(),
                lot.getExpirationDate(),
                item.getQuantity(),
                item.getReservedQuantity(),
                item.getStatus(),
                item.getReceivedAt()
        );
    }

    private boolean matchesInventoryQuery(InventoryViewDto dto, String normalizedQuery) {
        if (normalizedQuery == null) {
            return true;
        }
        return containsIgnoreCase(dto.productSku(), normalizedQuery)
                || containsIgnoreCase(dto.productName(), normalizedQuery)
                || containsIgnoreCase(dto.batchNumber(), normalizedQuery)
                || containsIgnoreCase(dto.shelfCode(), normalizedQuery);
    }

    private boolean containsIgnoreCase(String value, String normalizedNeedle) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(normalizedNeedle);
    }

    private String normalizeText(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed.toLowerCase(Locale.ROOT);
    }

    private int computePercentage(BigDecimal current, BigDecimal max) {
        if (current == null || max == null || max.compareTo(BigDecimal.ZERO) <= 0) {
            return 0;
        }
        return current.multiply(BigDecimal.valueOf(100))
                .divide(max, 0, RoundingMode.HALF_UP)
                .intValue();
    }

    private Optional<UserEntity> resolveCurrentUser() {
        return resolveAuthenticatedName().flatMap(userRepository::findByUsername);
    }

    private Long requireCurrentUserId() {
        return resolveCurrentUser()
                .map(UserEntity::getId)
                .orElseThrow(() -> new AuthenticationCredentialsNotFoundException(
                        "Hitelesített felhasználó szükséges a művelethez."
                ));
    }

    private Optional<String> resolveAuthenticatedName() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return Optional.empty();
        }
        String name = authentication.getName();
        if (name == null || name.isBlank() || ANONYMOUS_USER.equals(name)) {
            return Optional.empty();
        }
        return Optional.of(name);
    }

    private String formatRoleLabel(Role role) {
        return switch (role) {
            case ADMIN -> "Adminisztrátor";
            case DISPATCHER -> "Diszpécser";
            case WORKER -> "Raktáros";
        };
    }
}

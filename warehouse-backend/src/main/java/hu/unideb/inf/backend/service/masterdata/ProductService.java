package hu.unideb.inf.backend.service.masterdata;

import hu.unideb.inf.backend.model.entity.InventoryItemEntity;
import hu.unideb.inf.backend.model.entity.ProductEntity;
import hu.unideb.inf.backend.model.entity.ShelfEntity;
import hu.unideb.inf.backend.repository.InventoryItemRepository;
import hu.unideb.inf.backend.repository.ProductRepository;
import hu.unideb.inf.backend.repository.ShelfRepository;
import hu.unideb.inf.backend.security.AuthenticatedUserProvider;
import hu.unideb.inf.backend.service.audit.AuditService;
import hu.unideb.inf.core.dto.PageResponse;
import hu.unideb.inf.core.dto.ProductRequest;
import hu.unideb.inf.core.dto.ProductResponse;
import hu.unideb.inf.core.enums.InventoryStatus;
import hu.unideb.inf.core.enums.ZoneType;
import hu.unideb.inf.core.exception.CapacityViolation;
import hu.unideb.inf.core.exception.DuplicateResourceException;
import hu.unideb.inf.core.exception.ResourceNotFoundException;
import hu.unideb.inf.core.exception.ShelfCapacityExceededException;
import hu.unideb.inf.core.exception.ZoneMismatchException;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

@Service
@Transactional(readOnly = true)
public class ProductService {

    private static final String RESOURCE_TYPE = "Product";

    private final ProductRepository productRepository;
    private final InventoryItemRepository inventoryItemRepository;
    private final ShelfRepository shelfRepository;
    private final AuditService auditService;
    private final AuthenticatedUserProvider authenticatedUserProvider;

    public ProductService(
            ProductRepository productRepository,
            InventoryItemRepository inventoryItemRepository,
            ShelfRepository shelfRepository,
            AuditService auditService,
            AuthenticatedUserProvider authenticatedUserProvider
    ) {
        this.productRepository = Objects.requireNonNull(
                productRepository,
                "productRepository must not be null"
        );
        this.inventoryItemRepository = Objects.requireNonNull(
                inventoryItemRepository,
                "inventoryItemRepository must not be null"
        );
        this.shelfRepository = Objects.requireNonNull(
                shelfRepository,
                "shelfRepository must not be null"
        );
        this.auditService = Objects.requireNonNull(auditService, "auditService must not be null");
        this.authenticatedUserProvider = Objects.requireNonNull(
                authenticatedUserProvider,
                "authenticatedUserProvider must not be null"
        );
    }

    public PageResponse<ProductResponse> findAll(
            String search,
            ZoneType requiredZoneType,
            Boolean activeOnly,
            Pageable pageable
    ) {
        String normalizedSearch = normalizeSearch(search);
        boolean onlyActive = Boolean.TRUE.equals(activeOnly);
        if (normalizedSearch == null && requiredZoneType == null && !onlyActive
                && pageable != null && pageable.isPaged()) {
            return PageMapper.fromPage(productRepository.findAll(pageable).map(this::toResponse));
        }

        List<ProductEntity> candidates;
        if (requiredZoneType != null) {
            candidates = productRepository.findByRequiredZoneType(requiredZoneType);
        } else if (onlyActive) {
            candidates = productRepository.findAllByActiveTrue();
        } else {
            candidates = productRepository.findAll();
        }

        List<ProductResponse> items = candidates.stream()
                .filter(product -> !onlyActive || product.isActive())
                .filter(product -> matchesSearch(product, normalizedSearch))
                .map(this::toResponse)
                .toList();
        return PageMapper.paginate(items, pageable);
    }

    public ProductResponse findById(Long id) {
        return toResponse(getProductOrThrow(id));
    }

    public ProductResponse findBySku(String sku) {
        Objects.requireNonNull(sku, "sku must not be null");
        String trimmed = sku.trim();
        ProductEntity product = productRepository.findBySku(trimmed)
                .orElseThrow(() -> ResourceNotFoundException.of(RESOURCE_TYPE, trimmed));
        return toResponse(product);
    }

    public ProductResponse findByBarcode(String barcode) {
        Objects.requireNonNull(barcode, "barcode must not be null");
        String trimmed = barcode.trim();
        ProductEntity product = productRepository.findByBarcode(trimmed)
                .orElseThrow(() -> ResourceNotFoundException.of(RESOURCE_TYPE, trimmed));
        return toResponse(product);
    }

    @Transactional
    public ProductResponse create(ProductRequest request) {
        Objects.requireNonNull(request, "request must not be null");
        String sku = request.sku().trim();
        String barcode = request.barcode().trim();
        if (productRepository.existsBySku(sku)) {
            throw DuplicateResourceException.of(RESOURCE_TYPE, "sku", sku);
        }
        if (productRepository.existsByBarcode(barcode)) {
            throw DuplicateResourceException.of(RESOURCE_TYPE, "barcode", barcode);
        }

        ZoneType zoneType = request.requiredZoneType() != null ? request.requiredZoneType() : ZoneType.NORMAL;
        boolean active = request.active() == null || request.active();
        ProductEntity entity = new ProductEntity(
                sku,
                barcode,
                request.name().trim(),
                normalizeOptionalText(request.description()),
                request.unitWeightKg(),
                request.unitVolumeM3(),
                zoneType,
                request.minStockLevel(),
                active
        );
        entity.setRequiresExpiry(request.requiresExpiry());
        ProductEntity saved = productRepository.save(entity);
        auditService.recordEvent("PRODUCT", saved.getId(), "CREATED", "sku=" + saved.getSku(), currentActorId());
        return toResponse(saved);
    }

    @Transactional
    public ProductResponse update(Long id, ProductRequest request) {
        Objects.requireNonNull(request, "request must not be null");
        ProductEntity entity = getProductOrThrow(id);
        String sku = request.sku().trim();
        String barcode = request.barcode().trim();
        if (!entity.getSku().equals(sku) && productRepository.existsBySku(sku)) {
            throw DuplicateResourceException.of(RESOURCE_TYPE, "sku", sku);
        }
        if (!entity.getBarcode().equals(barcode) && productRepository.existsByBarcode(barcode)) {
            throw DuplicateResourceException.of(RESOURCE_TYPE, "barcode", barcode);
        }

        ZoneType newZoneType = request.requiredZoneType() != null
                ? request.requiredZoneType()
                : entity.getRequiredZoneType();
        synchronizeLiveStockOnUpdate(entity, sku, request.unitWeightKg(), request.unitVolumeM3(), newZoneType);

        entity.setSku(sku);
        entity.setBarcode(barcode);
        entity.setName(request.name().trim());
        entity.setDescription(normalizeOptionalText(request.description()));
        entity.setUnitWeightKg(request.unitWeightKg());
        entity.setUnitVolumeM3(request.unitVolumeM3());
        entity.setRequiredZoneType(newZoneType);
        entity.setMinStockLevel(request.minStockLevel());
        entity.setRequiresExpiry(request.requiresExpiry());
        if (request.active() != null) {
            entity.setActive(request.active());
        }
        ProductEntity saved = productRepository.save(entity);
        auditService.recordEvent("PRODUCT", saved.getId(), "UPDATED", "sku=" + saved.getSku(), currentActorId());
        return toResponse(saved);
    }

    @Transactional
    public ProductResponse deactivate(Long id) {
        ProductEntity entity = getProductOrThrow(id);
        entity.setActive(false);
        ProductEntity saved = productRepository.save(entity);
        auditService.recordEvent("PRODUCT", saved.getId(), "DEACTIVATED", "sku=" + saved.getSku(), currentActorId());
        return toResponse(saved);
    }

    private Long currentActorId() {
        return authenticatedUserProvider.findCurrentUserId().orElse(null);
    }

    private void synchronizeLiveStockOnUpdate(
            ProductEntity entity,
            String sku,
            BigDecimal newUnitWeightKg,
            BigDecimal newUnitVolumeM3,
            ZoneType newZoneType
    ) {
        boolean zoneChanged = entity.getRequiredZoneType() != newZoneType;
        boolean weightChanged = entity.getUnitWeightKg().compareTo(newUnitWeightKg) != 0;
        boolean volumeChanged = entity.getUnitVolumeM3().compareTo(newUnitVolumeM3) != 0;
        if (!zoneChanged && !weightChanged && !volumeChanged) {
            return;
        }

        List<InventoryItemEntity> liveItems = inventoryItemRepository.findByLotProductId(entity.getId()).stream()
                .filter(item -> item.getStatus() != InventoryStatus.DEPLETED && item.getQuantity() > 0)
                .toList();
        if (liveItems.isEmpty()) {
            return;
        }

        if (zoneChanged) {
            for (InventoryItemEntity item : liveItems) {
                ShelfEntity shelf = item.getShelf();
                if (shelf.getZone().getZoneType() != newZoneType) {
                    throw new ZoneMismatchException(sku, newZoneType, shelf.getCode(), shelf.getZone().getZoneType());
                }
            }
        }

        if (weightChanged || volumeChanged) {
            BigDecimal weightDeltaPerUnit = newUnitWeightKg.subtract(entity.getUnitWeightKg());
            BigDecimal volumeDeltaPerUnit = newUnitVolumeM3.subtract(entity.getUnitVolumeM3());
            Map<Long, ShelfEntity> shelvesById = new LinkedHashMap<>();
            Map<Long, Integer> quantityByShelf = new LinkedHashMap<>();
            for (InventoryItemEntity item : liveItems) {
                ShelfEntity shelf = item.getShelf();
                shelvesById.putIfAbsent(shelf.getId(), shelf);
                quantityByShelf.merge(shelf.getId(), item.getQuantity(), Integer::sum);
            }

            for (Map.Entry<Long, Integer> entry : quantityByShelf.entrySet()) {
                ShelfEntity shelf = shelvesById.get(entry.getKey());
                BigDecimal qty = BigDecimal.valueOf(entry.getValue());
                BigDecimal newWeight = shelf.getCurrentWeightKg()
                        .add(weightDeltaPerUnit.multiply(qty))
                        .max(BigDecimal.ZERO);
                BigDecimal newVolume = shelf.getCurrentVolumeM3()
                        .add(volumeDeltaPerUnit.multiply(qty))
                        .max(BigDecimal.ZERO);

                List<CapacityViolation> violations = new ArrayList<>();
                if (newWeight.compareTo(shelf.getMaxWeightKg()) > 0) {
                    violations.add(new CapacityViolation("weight", shelf.getMaxWeightKg(), newWeight, "kg"));
                }
                if (newVolume.compareTo(shelf.getMaxVolumeM3()) > 0) {
                    violations.add(new CapacityViolation("volume", shelf.getMaxVolumeM3(), newVolume, "m³"));
                }
                if (!violations.isEmpty()) {
                    throw new ShelfCapacityExceededException(shelf.getCode(), violations);
                }

                shelf.setCurrentWeightKg(newWeight);
                shelf.setCurrentVolumeM3(newVolume);
                shelfRepository.save(shelf);
            }
        }
    }

    private ProductEntity getProductOrThrow(Long id) {
        Objects.requireNonNull(id, "id must not be null");
        return productRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of(RESOURCE_TYPE, id));
    }

    private String normalizeOptionalText(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String normalizeSearch(String search) {
        String trimmed = normalizeOptionalText(search);
        return trimmed == null ? null : trimmed.toLowerCase(Locale.ROOT);
    }

    private boolean matchesSearch(ProductEntity product, String normalizedSearch) {
        if (normalizedSearch == null) {
            return true;
        }
        return containsIgnoreCase(product.getSku(), normalizedSearch)
                || containsIgnoreCase(product.getBarcode(), normalizedSearch)
                || containsIgnoreCase(product.getName(), normalizedSearch);
    }

    private boolean containsIgnoreCase(String value, String needle) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(needle);
    }

    private ProductResponse toResponse(ProductEntity entity) {
        return new ProductResponse(
                entity.getId(),
                entity.getSku(),
                entity.getBarcode(),
                entity.getName(),
                entity.getDescription(),
                entity.getUnitWeightKg(),
                entity.getUnitVolumeM3(),
                entity.isRequiresExpiry(),
                entity.getRequiredZoneType(),
                entity.getMinStockLevel(),
                entity.isActive(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}

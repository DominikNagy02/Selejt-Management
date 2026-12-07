package hu.unideb.inf.backend.service.masterdata;

import hu.unideb.inf.backend.model.entity.InventoryItemEntity;
import hu.unideb.inf.backend.model.entity.ProductEntity;
import hu.unideb.inf.backend.model.entity.ShelfEntity;
import hu.unideb.inf.backend.model.entity.ZoneEntity;
import hu.unideb.inf.backend.repository.InventoryItemRepository;
import hu.unideb.inf.backend.repository.ShelfRepository;
import hu.unideb.inf.backend.repository.ZoneRepository;
import hu.unideb.inf.backend.security.AuthenticatedUserProvider;
import hu.unideb.inf.backend.service.audit.AuditService;
import hu.unideb.inf.core.dto.PageResponse;
import hu.unideb.inf.core.dto.ShelfRequest;
import hu.unideb.inf.core.dto.ShelfResponse;
import hu.unideb.inf.core.enums.InventoryStatus;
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
import java.util.List;
import java.util.Objects;

@Service
@Transactional(readOnly = true)
public class ShelfService {

    private static final String RESOURCE_TYPE = "Shelf";
    private static final String ZONE_RESOURCE_TYPE = "Zone";

    private final ShelfRepository shelfRepository;
    private final ZoneRepository zoneRepository;
    private final InventoryItemRepository inventoryItemRepository;
    private final AuditService auditService;
    private final AuthenticatedUserProvider authenticatedUserProvider;

    public ShelfService(
            ShelfRepository shelfRepository,
            ZoneRepository zoneRepository,
            InventoryItemRepository inventoryItemRepository,
            AuditService auditService,
            AuthenticatedUserProvider authenticatedUserProvider
    ) {
        this.shelfRepository = Objects.requireNonNull(
                shelfRepository,
                "shelfRepository must not be null"
        );
        this.zoneRepository = Objects.requireNonNull(
                zoneRepository,
                "zoneRepository must not be null"
        );
        this.inventoryItemRepository = Objects.requireNonNull(
                inventoryItemRepository,
                "inventoryItemRepository must not be null"
        );
        this.auditService = Objects.requireNonNull(auditService, "auditService must not be null");
        this.authenticatedUserProvider = Objects.requireNonNull(
                authenticatedUserProvider,
                "authenticatedUserProvider must not be null"
        );
    }

    public PageResponse<ShelfResponse> findAll(
            Long warehouseId,
            Long zoneId,
            Boolean activeOnly,
            Pageable pageable
    ) {
        boolean onlyActive = Boolean.TRUE.equals(activeOnly);
        if (warehouseId == null && zoneId == null && !onlyActive && pageable != null && pageable.isPaged()) {
            return PageMapper.fromPage(shelfRepository.findAll(pageable).map(this::toResponse));
        }

        List<ShelfEntity> candidates;
        if (zoneId != null) {
            candidates = onlyActive
                    ? shelfRepository.findByZoneIdAndActiveTrue(zoneId)
                    : shelfRepository.findByZoneId(zoneId);
        } else if (warehouseId != null) {
            candidates = shelfRepository.findByZoneWarehouseId(warehouseId);
        } else {
            candidates = shelfRepository.findAll();
        }

        List<ShelfResponse> items = candidates.stream()
                .filter(shelf -> warehouseId == null || shelf.getZone().getWarehouse().getId().equals(warehouseId))
                .filter(shelf -> !onlyActive || shelf.isActive())
                .map(this::toResponse)
                .toList();
        return PageMapper.paginate(items, pageable);
    }

    public ShelfResponse findById(Long id) {
        return toResponse(getShelfOrThrow(id));
    }

    public ShelfResponse findByCode(String code) {
        Objects.requireNonNull(code, "code must not be null");
        String trimmed = code.trim();
        ShelfEntity shelf = shelfRepository.findByCode(trimmed)
                .orElseThrow(() -> ResourceNotFoundException.of(RESOURCE_TYPE, trimmed));
        return toResponse(shelf);
    }

    @Transactional
    public ShelfResponse create(ShelfRequest request) {
        validateDimensions(request);
        ZoneEntity zone = getZoneOrThrow(request.zoneId());
        String code = request.code().trim();
        if (shelfRepository.existsByCode(code)) {
            throw DuplicateResourceException.of(RESOURCE_TYPE, "code", code);
        }

        boolean active = request.active() == null || request.active();
        ShelfEntity entity = new ShelfEntity(
                zone,
                code,
                request.storageType(),
                request.maxTiers(),
                request.maxWeightKg(),
                request.maxVolumeM3(),
                active
        );
        ShelfEntity saved = shelfRepository.save(entity);
        auditService.recordEvent("SHELF", saved.getId(), "CREATED", "code=" + saved.getCode(), currentActorId());
        return toResponse(saved);
    }

    @Transactional
    public ShelfResponse update(Long id, ShelfRequest request) {
        validateDimensions(request);
        ShelfEntity entity = getShelfOrThrow(id);
        ZoneEntity zone = getZoneOrThrow(request.zoneId());
        String code = request.code().trim();
        if (!entity.getCode().equals(code) && shelfRepository.existsByCode(code)) {
            throw DuplicateResourceException.of(RESOURCE_TYPE, "code", code);
        }

        ensureMaxNotBelowCurrent(code, entity, request.maxWeightKg(), request.maxVolumeM3());
        validateLiveStockCompatibility(code, entity, zone, request.maxTiers());

        entity.setZone(zone);
        entity.setCode(code);
        entity.setStorageType(request.storageType());
        entity.setMaxTiers(request.maxTiers());
        entity.setMaxWeightKg(request.maxWeightKg());
        entity.setMaxVolumeM3(request.maxVolumeM3());
        if (request.active() != null) {
            entity.setActive(request.active());
        }
        ShelfEntity saved = shelfRepository.save(entity);
        auditService.recordEvent("SHELF", saved.getId(), "UPDATED", "code=" + saved.getCode(), currentActorId());
        return toResponse(saved);
    }

    @Transactional
    public ShelfResponse deactivate(Long id) {
        ShelfEntity entity = getShelfOrThrow(id);
        entity.setActive(false);
        ShelfEntity saved = shelfRepository.save(entity);
        auditService.recordEvent("SHELF", saved.getId(), "DEACTIVATED", "code=" + saved.getCode(), currentActorId());
        return toResponse(saved);
    }

    private Long currentActorId() {
        return authenticatedUserProvider.findCurrentUserId().orElse(null);
    }

    private void validateDimensions(ShelfRequest request) {
        Objects.requireNonNull(request, "request must not be null");
        Objects.requireNonNull(request.storageType(), "storageType must not be null");
        Objects.requireNonNull(request.maxWeightKg(), "maxWeightKg must not be null");
        Objects.requireNonNull(request.maxVolumeM3(), "maxVolumeM3 must not be null");
        if (request.maxTiers() < 1) {
            throw new IllegalArgumentException("maxTiers must be at least 1");
        }
        if (request.maxWeightKg().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("maxWeightKg must be positive");
        }
        if (request.maxVolumeM3().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("maxVolumeM3 must be positive");
        }
    }

    private void ensureMaxNotBelowCurrent(
            String shelfCode,
            ShelfEntity entity,
            BigDecimal newMaxWeightKg,
            BigDecimal newMaxVolumeM3
    ) {
        List<CapacityViolation> violations = new ArrayList<>();
        if (newMaxWeightKg.compareTo(entity.getCurrentWeightKg()) < 0) {
            violations.add(new CapacityViolation(
                    "weight",
                    newMaxWeightKg,
                    entity.getCurrentWeightKg(),
                    "kg"
            ));
        }
        if (newMaxVolumeM3.compareTo(entity.getCurrentVolumeM3()) < 0) {
            violations.add(new CapacityViolation(
                    "volume",
                    newMaxVolumeM3,
                    entity.getCurrentVolumeM3(),
                    "m³"
            ));
        }
        if (!violations.isEmpty()) {
            throw new ShelfCapacityExceededException(shelfCode, violations);
        }
    }

    private void validateLiveStockCompatibility(
            String shelfCode,
            ShelfEntity entity,
            ZoneEntity targetZone,
            int newMaxTiers
    ) {
        boolean tiersReduced = newMaxTiers < entity.getMaxTiers();
        boolean zoneTypeChanged = entity.getZone().getZoneType() != targetZone.getZoneType();
        if (!tiersReduced && !zoneTypeChanged) {
            return;
        }
        List<InventoryItemEntity> liveItems = inventoryItemRepository.findByShelfId(entity.getId()).stream()
                .filter(item -> item.getStatus() != InventoryStatus.DEPLETED && item.getQuantity() > 0)
                .toList();
        if (tiersReduced) {
            int maxOccupiedTier = liveItems.stream()
                    .mapToInt(InventoryItemEntity::getTierLevel)
                    .filter(tier -> tier >= newMaxTiers)
                    .max()
                    .orElse(-1);
            if (maxOccupiedTier >= 0) {
                throw new ShelfCapacityExceededException(
                        shelfCode,
                        List.of(new CapacityViolation(
                                "tiers",
                                BigDecimal.valueOf(newMaxTiers),
                                BigDecimal.valueOf(maxOccupiedTier + 1),
                                "tier"
                        )),
                        "A polc (" + shelfCode + ") szintszáma nem csökkenthető " + newMaxTiers
                                + " alá, mert a(z) " + maxOccupiedTier + ". szinten aktív készlet található."
                );
            }
        }
        if (zoneTypeChanged) {
            for (InventoryItemEntity item : liveItems) {
                ProductEntity product = item.getLot().getProduct();
                if (product.getRequiredZoneType() != targetZone.getZoneType()) {
                    throw new ZoneMismatchException(
                            product.getSku(),
                            product.getRequiredZoneType(),
                            shelfCode,
                            targetZone.getZoneType()
                    );
                }
            }
        }
    }

    private ShelfEntity getShelfOrThrow(Long id) {
        Objects.requireNonNull(id, "id must not be null");
        return shelfRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of(RESOURCE_TYPE, id));
    }

    private ZoneEntity getZoneOrThrow(Long zoneId) {
        Objects.requireNonNull(zoneId, "zoneId must not be null");
        return zoneRepository.findById(zoneId)
                .orElseThrow(() -> ResourceNotFoundException.of(ZONE_RESOURCE_TYPE, zoneId));
    }

    private ShelfResponse toResponse(ShelfEntity entity) {
        return new ShelfResponse(
                entity.getId(),
                entity.getZone().getId(),
                entity.getZone().getCode(),
                entity.getCode(),
                entity.getStorageType(),
                entity.getMaxTiers(),
                entity.getMaxWeightKg(),
                entity.getMaxVolumeM3(),
                entity.getCurrentWeightKg(),
                entity.getCurrentVolumeM3(),
                entity.isActive(),
                entity.getCreatedAt(),
                entity.getUpdatedAt()
        );
    }
}

package hu.unideb.inf.backend.service.report;

import hu.unideb.inf.backend.model.entity.InventoryItemEntity;
import hu.unideb.inf.backend.model.entity.ProductEntity;
import hu.unideb.inf.backend.model.entity.StockMovementEntity;
import hu.unideb.inf.backend.repository.InventoryItemRepository;
import hu.unideb.inf.backend.repository.ProductRepository;
import hu.unideb.inf.backend.service.audit.AuditService;
import hu.unideb.inf.backend.service.masterdata.PageMapper;
import hu.unideb.inf.core.dto.AuditLogResponse;
import hu.unideb.inf.core.dto.InventorySummaryItemDto;
import hu.unideb.inf.core.dto.PageResponse;
import hu.unideb.inf.core.enums.InventoryStatus;
import hu.unideb.inf.core.enums.MovementType;
import hu.unideb.inf.core.enums.ZoneType;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@Transactional(readOnly = true)
public class ReportService {

    private final ProductRepository productRepository;
    private final InventoryItemRepository inventoryItemRepository;
    private final AuditService auditService;

    public ReportService(
            ProductRepository productRepository,
            InventoryItemRepository inventoryItemRepository,
            AuditService auditService
    ) {
        this.productRepository = Objects.requireNonNull(productRepository, "productRepository must not be null");
        this.inventoryItemRepository = Objects.requireNonNull(
                inventoryItemRepository,
                "inventoryItemRepository must not be null"
        );
        this.auditService = Objects.requireNonNull(auditService, "auditService must not be null");
    }

    public List<InventorySummaryItemDto> inventorySummary(
            Long warehouseId,
            ZoneType zoneType,
            Boolean belowMinimumOnly
    ) {
        Map<Long, int[]> totalsByProduct = new HashMap<>();
        for (InventoryItemEntity item : inventoryItemRepository.findAll()) {
            if (item.getStatus() != InventoryStatus.STORED) {
                continue;
            }
            if (warehouseId != null
                    && !item.getShelf().getZone().getWarehouse().getId().equals(warehouseId)) {
                continue;
            }
            Long productId = item.getLot().getProduct().getId();
            int[] totals = totalsByProduct.computeIfAbsent(productId, key -> new int[2]);
            totals[0] += item.getQuantity();
            totals[1] += item.getReservedQuantity();
        }

        boolean onlyBelowMin = Boolean.TRUE.equals(belowMinimumOnly);
        return productRepository.findAllByActiveTrue().stream()
                .filter(product -> zoneType == null || product.getRequiredZoneType() == zoneType)
                .map(product -> toSummaryDto(product, totalsByProduct.get(product.getId())))
                .filter(dto -> !onlyBelowMin || dto.belowMinimum())
                .sorted(Comparator.comparing(InventorySummaryItemDto::productSku))
                .toList();
    }

    public MovementHistoryReportResponse movementHistory(
            MovementType movementType,
            Long productId,
            Instant from,
            Instant to,
            Pageable pageable
    ) {
        List<StockMovementEntity> filtered = auditService.queryMovements(
                movementType,
                productId,
                null,
                null,
                null,
                null,
                from,
                to
        );

        Map<MovementType, long[]> rawTotals = new EnumMap<>(MovementType.class);
        long totalQuantity = 0;
        for (StockMovementEntity movement : filtered) {
            totalQuantity += movement.getQuantity();
            long[] bucket = rawTotals.computeIfAbsent(movement.getMovementType(), key -> new long[2]);
            bucket[0] += 1;
            bucket[1] += movement.getQuantity();
        }

        Map<MovementType, MovementHistoryReportResponse.MovementTypeSummary> totalsByType =
                new EnumMap<>(MovementType.class);
        for (Map.Entry<MovementType, long[]> entry : rawTotals.entrySet()) {
            totalsByType.put(
                    entry.getKey(),
                    new MovementHistoryReportResponse.MovementTypeSummary(entry.getValue()[0], entry.getValue()[1])
            );
        }

        List<Long> userIds = filtered.stream()
                .map(StockMovementEntity::getPerformedBy)
                .toList();
        Map<Long, String> usernames = auditService.loadUsernames(userIds);
        List<AuditLogResponse> responses = filtered.stream()
                .map(m -> auditService.toResponse(m, usernames.get(m.getPerformedBy())))
                .toList();
        PageResponse<AuditLogResponse> page = PageMapper.paginate(responses, pageable);

        return new MovementHistoryReportResponse(
                from,
                to,
                filtered.size(),
                totalQuantity,
                totalsByType,
                page
        );
    }

    private InventorySummaryItemDto toSummaryDto(ProductEntity product, int[] totals) {
        int totalQty = totals != null ? totals[0] : 0;
        int reservedQty = totals != null ? totals[1] : 0;
        int availableQty = Math.max(0, totalQty - reservedQty);
        boolean belowMinimum = availableQty < product.getMinStockLevel();
        return new InventorySummaryItemDto(
                product.getId(),
                product.getSku(),
                product.getName(),
                totalQty,
                reservedQty,
                availableQty,
                product.getMinStockLevel(),
                belowMinimum
        );
    }
}

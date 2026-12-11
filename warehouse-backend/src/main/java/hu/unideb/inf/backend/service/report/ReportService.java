package hu.unideb.inf.backend.service.report;

import hu.unideb.inf.backend.model.entity.ProductEntity;
import hu.unideb.inf.backend.repository.InventoryItemRepository;
import hu.unideb.inf.backend.repository.InventoryItemRepository.ProductStockSummary;
import hu.unideb.inf.backend.repository.ProductRepository;
import hu.unideb.inf.backend.repository.StockMovementRepository.MovementTypeAggregate;
import hu.unideb.inf.backend.service.audit.AuditService;
import hu.unideb.inf.core.dto.AuditLogResponse;
import hu.unideb.inf.core.dto.InventorySummaryItemDto;
import hu.unideb.inf.core.dto.MovementHistoryReportResponse;
import hu.unideb.inf.core.dto.PageResponse;
import hu.unideb.inf.core.enums.InventoryStatus;
import hu.unideb.inf.core.enums.MovementType;
import hu.unideb.inf.core.enums.ZoneType;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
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
        List<ProductStockSummary> stockSummaries = warehouseId != null
                ? inventoryItemRepository.aggregateStockByProductAndWarehouse(InventoryStatus.STORED, warehouseId)
                : inventoryItemRepository.aggregateStockByProduct(InventoryStatus.STORED);

        Map<Long, ProductStockSummary> totalsByProduct = new HashMap<>(stockSummaries.size());
        for (ProductStockSummary summary : stockSummaries) {
            totalsByProduct.put(summary.getProductId(), summary);
        }

        List<ProductEntity> products = zoneType != null
                ? productRepository.findByRequiredZoneTypeAndActiveTrueOrderBySkuAsc(zoneType)
                : productRepository.findAllByActiveTrueOrderBySkuAsc();

        boolean onlyBelowMin = Boolean.TRUE.equals(belowMinimumOnly);
        return products.stream()
                .map(product -> toSummaryDto(product, totalsByProduct.get(product.getId())))
                .filter(dto -> !onlyBelowMin || dto.belowMinimum())
                .toList();
    }

    public MovementHistoryReportResponse movementHistory(
            MovementType movementType,
            Long productId,
            Instant from,
            Instant to,
            Pageable pageable
    ) {
        PageResponse<AuditLogResponse> page = auditService.findMovements(
                movementType,
                productId,
                null,
                null,
                null,
                null,
                from,
                to,
                pageable
        );

        List<MovementTypeAggregate> aggregates = auditService.aggregateMovements(
                movementType,
                productId,
                from,
                to
        );

        Map<MovementType, MovementHistoryReportResponse.MovementTypeSummary> totalsByType =
                new EnumMap<>(MovementType.class);
        long totalMovements = 0;
        long totalQuantity = 0;
        for (MovementTypeAggregate aggregate : aggregates) {
            long count = aggregate.getMovementCount();
            long quantity = aggregate.getTotalQuantity();
            totalMovements += count;
            totalQuantity += quantity;
            totalsByType.put(
                    aggregate.getMovementType(),
                    new MovementHistoryReportResponse.MovementTypeSummary(count, quantity)
            );
        }

        return new MovementHistoryReportResponse(
                from,
                to,
                totalMovements,
                totalQuantity,
                totalsByType,
                page
        );
    }

    private InventorySummaryItemDto toSummaryDto(ProductEntity product, ProductStockSummary totals) {
        int totalQty = totals != null ? totals.getTotalQuantity().intValue() : 0;
        int reservedQty = totals != null ? totals.getReservedQuantity().intValue() : 0;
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

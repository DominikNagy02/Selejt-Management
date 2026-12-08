package hu.unideb.inf.backend.repository;

import hu.unideb.inf.backend.model.entity.InventoryItemEntity;
import hu.unideb.inf.core.enums.InventoryStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface InventoryItemRepository
        extends JpaRepository<InventoryItemEntity, Long>, JpaSpecificationExecutor<InventoryItemEntity> {

    interface ProductStockSummary {
        Long getProductId();

        Long getTotalQuantity();

        Long getReservedQuantity();
    }

    @Override
    @EntityGraph(attributePaths = {"shelf", "shelf.zone", "shelf.zone.warehouse", "lot", "lot.product"})
    List<InventoryItemEntity> findAll();

    @Override
    @EntityGraph(attributePaths = {"shelf", "shelf.zone", "shelf.zone.warehouse", "lot", "lot.product"})
    Page<InventoryItemEntity> findAll(Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"shelf", "shelf.zone", "shelf.zone.warehouse", "lot", "lot.product"})
    List<InventoryItemEntity> findAll(Specification<InventoryItemEntity> spec);

    @Override
    @EntityGraph(attributePaths = {"shelf", "shelf.zone", "shelf.zone.warehouse", "lot", "lot.product"})
    List<InventoryItemEntity> findAll(Specification<InventoryItemEntity> spec, Sort sort);

    @Override
    @EntityGraph(attributePaths = {"shelf", "shelf.zone", "shelf.zone.warehouse", "lot", "lot.product"})
    Page<InventoryItemEntity> findAll(Specification<InventoryItemEntity> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"shelf", "shelf.zone", "shelf.zone.warehouse", "lot", "lot.product"})
    @Query("SELECT i FROM InventoryItemEntity i")
    List<InventoryItemEntity> findAllWithDetails();

    @EntityGraph(attributePaths = {"shelf", "shelf.zone", "shelf.zone.warehouse", "lot", "lot.product"})
    @Query("SELECT i FROM InventoryItemEntity i WHERE i.shelf.id = :shelfId")
    List<InventoryItemEntity> findByShelfIdWithDetails(@Param("shelfId") Long shelfId);

    Optional<InventoryItemEntity> findByShelfIdAndLotIdAndTierLevel(Long shelfId, Long lotId, int tierLevel);

    @EntityGraph(attributePaths = {"shelf", "shelf.zone", "shelf.zone.warehouse", "lot", "lot.product"})
    List<InventoryItemEntity> findByShelfId(Long shelfId);

    @EntityGraph(attributePaths = {"shelf", "shelf.zone", "shelf.zone.warehouse", "lot", "lot.product"})
    List<InventoryItemEntity> findByLotId(Long lotId);

    @EntityGraph(attributePaths = {"shelf", "shelf.zone", "shelf.zone.warehouse", "lot", "lot.product"})
    List<InventoryItemEntity> findByStatusAndLotId(InventoryStatus status, Long lotId);

    @EntityGraph(attributePaths = {"shelf", "shelf.zone", "shelf.zone.warehouse", "lot", "lot.product"})
    List<InventoryItemEntity> findByLotProductId(Long productId);

    @EntityGraph(attributePaths = {"shelf", "shelf.zone", "shelf.zone.warehouse", "lot", "lot.product"})
    List<InventoryItemEntity> findByLotProductIdAndStatus(Long productId, InventoryStatus status);

    @EntityGraph(attributePaths = {"shelf", "shelf.zone", "shelf.zone.warehouse", "lot", "lot.product"})
    List<InventoryItemEntity> findByShelfZoneWarehouseId(Long warehouseId);

    @Query("""
            SELECT l.product.id AS productId,
                   COALESCE(SUM(i.quantity), 0) AS totalQuantity,
                   COALESCE(SUM(i.reservedQuantity), 0) AS reservedQuantity
            FROM InventoryItemEntity i
            JOIN i.lot l
            WHERE i.status = :status
            GROUP BY l.product.id
            """)
    List<ProductStockSummary> aggregateStockByProduct(@Param("status") InventoryStatus status);

    @Query("""
            SELECT l.product.id AS productId,
                   COALESCE(SUM(i.quantity), 0) AS totalQuantity,
                   COALESCE(SUM(i.reservedQuantity), 0) AS reservedQuantity
            FROM InventoryItemEntity i
            JOIN i.lot l
            JOIN i.shelf s
            JOIN s.zone z
            WHERE i.status = :status
              AND z.warehouse.id = :warehouseId
            GROUP BY l.product.id
            """)
    List<ProductStockSummary> aggregateStockByProductAndWarehouse(
            @Param("status") InventoryStatus status,
            @Param("warehouseId") Long warehouseId
    );
}

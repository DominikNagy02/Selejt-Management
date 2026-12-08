package hu.unideb.inf.backend.repository;

import hu.unideb.inf.backend.model.entity.StockMovementEntity;
import hu.unideb.inf.core.enums.MovementType;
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

import java.time.Instant;
import java.util.List;

@Repository
public interface StockMovementRepository
        extends JpaRepository<StockMovementEntity, Long>, JpaSpecificationExecutor<StockMovementEntity> {

    interface MovementTypeAggregate {
        MovementType getMovementType();

        Long getMovementCount();

        Long getTotalQuantity();
    }

    @Override
    @EntityGraph(attributePaths = {"lot", "lot.product", "fromShelf", "toShelf", "task", "deliveryOrder"})
    List<StockMovementEntity> findAll(Specification<StockMovementEntity> spec);

    @Override
    @EntityGraph(attributePaths = {"lot", "lot.product", "fromShelf", "toShelf", "task", "deliveryOrder"})
    List<StockMovementEntity> findAll(Specification<StockMovementEntity> spec, Sort sort);

    @Override
    @EntityGraph(attributePaths = {"lot", "lot.product", "fromShelf", "toShelf", "task", "deliveryOrder"})
    Page<StockMovementEntity> findAll(Specification<StockMovementEntity> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"lot", "lot.product", "fromShelf", "toShelf", "task", "deliveryOrder"})
    List<StockMovementEntity> findByLotId(Long lotId);

    @EntityGraph(attributePaths = {"lot", "lot.product", "fromShelf", "toShelf", "task", "deliveryOrder"})
    List<StockMovementEntity> findByMovementType(MovementType movementType);

    @EntityGraph(attributePaths = {"lot", "lot.product", "fromShelf", "toShelf", "task", "deliveryOrder"})
    List<StockMovementEntity> findByCreatedAtBetween(Instant from, Instant to);

    @EntityGraph(attributePaths = {"lot", "lot.product", "fromShelf", "toShelf", "task", "deliveryOrder"})
    List<StockMovementEntity> findByMovementTypeAndCreatedAtBetween(
            MovementType movementType,
            Instant from,
            Instant to
    );

    @EntityGraph(attributePaths = {"lot", "lot.product", "fromShelf", "toShelf", "task", "deliveryOrder"})
    List<StockMovementEntity> findByTaskId(Long taskId);

    @EntityGraph(attributePaths = {"lot", "lot.product", "fromShelf", "toShelf", "task", "deliveryOrder"})
    List<StockMovementEntity> findByDeliveryOrderId(Long deliveryOrderId);

    @Query("""
            SELECT m.movementType AS movementType,
                   COUNT(m.id) AS movementCount,
                   COALESCE(SUM(m.quantity), 0) AS totalQuantity
            FROM StockMovementEntity m
            JOIN m.lot l
            WHERE (:movementType IS NULL OR m.movementType = :movementType)
              AND (:productId IS NULL OR l.product.id = :productId)
              AND (:from IS NULL OR m.createdAt >= :from)
              AND (:to IS NULL OR m.createdAt <= :to)
            GROUP BY m.movementType
            """)
    List<MovementTypeAggregate> aggregateByMovementType(
            @Param("movementType") MovementType movementType,
            @Param("productId") Long productId,
            @Param("from") Instant from,
            @Param("to") Instant to
    );
}

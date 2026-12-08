package hu.unideb.inf.backend.repository;

import hu.unideb.inf.backend.model.entity.ShelfEntity;
import hu.unideb.inf.core.enums.ZoneType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ShelfRepository extends JpaRepository<ShelfEntity, Long> {

    @Override
    @EntityGraph(attributePaths = {"zone", "zone.warehouse"})
    List<ShelfEntity> findAll();

    @Override
    @EntityGraph(attributePaths = {"zone", "zone.warehouse"})
    Page<ShelfEntity> findAll(Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"zone", "zone.warehouse"})
    Optional<ShelfEntity> findById(Long id);

    @EntityGraph(attributePaths = {"zone", "zone.warehouse"})
    Optional<ShelfEntity> findByCode(String code);

    boolean existsByCode(String code);

    @EntityGraph(attributePaths = {"zone", "zone.warehouse"})
    List<ShelfEntity> findByZoneId(Long zoneId);

    @EntityGraph(attributePaths = {"zone", "zone.warehouse"})
    List<ShelfEntity> findByZoneIdAndActiveTrue(Long zoneId);

    @EntityGraph(attributePaths = {"zone", "zone.warehouse"})
    List<ShelfEntity> findByZoneWarehouseId(Long warehouseId);

    @EntityGraph(attributePaths = {"zone", "zone.warehouse"})
    @Query("""
            SELECT s FROM ShelfEntity s
            WHERE s.active = true
              AND s.zone.active = true
              AND s.zone.warehouse.active = true
              AND s.zone.zoneType = :zoneType
            """)
    List<ShelfEntity> findActiveByZoneType(@Param("zoneType") ZoneType zoneType);

    @EntityGraph(attributePaths = {"zone", "zone.warehouse"})
    @Query("""
            SELECT s FROM ShelfEntity s
            WHERE s.active = true
              AND s.zone.active = true
              AND s.zone.warehouse.active = true
              AND s.zone.zoneType = :zoneType
              AND s.zone.warehouse.id = :warehouseId
            """)
    List<ShelfEntity> findActiveByZoneTypeAndWarehouseId(
            @Param("zoneType") ZoneType zoneType,
            @Param("warehouseId") Long warehouseId
    );
}

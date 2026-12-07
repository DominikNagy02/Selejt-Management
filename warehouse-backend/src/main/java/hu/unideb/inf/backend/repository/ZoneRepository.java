package hu.unideb.inf.backend.repository;

import hu.unideb.inf.backend.model.entity.ZoneEntity;
import hu.unideb.inf.core.enums.ZoneType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ZoneRepository extends JpaRepository<ZoneEntity, Long> {

    @Override
    @EntityGraph(attributePaths = {"warehouse"})
    List<ZoneEntity> findAll();

    @Override
    @EntityGraph(attributePaths = {"warehouse"})
    Page<ZoneEntity> findAll(Pageable pageable);

    @Override
    @EntityGraph(attributePaths = {"warehouse"})
    Optional<ZoneEntity> findById(Long id);

    @EntityGraph(attributePaths = {"warehouse"})
    Optional<ZoneEntity> findByWarehouseIdAndCode(Long warehouseId, String code);

    boolean existsByWarehouseIdAndCode(Long warehouseId, String code);

    @EntityGraph(attributePaths = {"warehouse"})
    List<ZoneEntity> findByWarehouseId(Long warehouseId);

    @EntityGraph(attributePaths = {"warehouse"})
    List<ZoneEntity> findByWarehouseIdAndActiveTrue(Long warehouseId);

    @EntityGraph(attributePaths = {"warehouse"})
    List<ZoneEntity> findByZoneTypeAndActiveTrue(ZoneType zoneType);
}

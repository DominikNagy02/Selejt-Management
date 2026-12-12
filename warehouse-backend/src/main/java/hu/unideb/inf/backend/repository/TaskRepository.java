package hu.unideb.inf.backend.repository;

import hu.unideb.inf.backend.model.entity.TaskEntity;
import hu.unideb.inf.core.enums.TaskStatus;
import hu.unideb.inf.core.enums.TaskType;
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

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface TaskRepository
        extends JpaRepository<TaskEntity, Long>, JpaSpecificationExecutor<TaskEntity> {

    @Override
    @EntityGraph(attributePaths = {"deliveryOrder"})
    List<TaskEntity> findAll(Specification<TaskEntity> spec);

    @Override
    @EntityGraph(attributePaths = {"deliveryOrder"})
    List<TaskEntity> findAll(Specification<TaskEntity> spec, Sort sort);

    @Override
    @EntityGraph(attributePaths = {"deliveryOrder"})
    Page<TaskEntity> findAll(Specification<TaskEntity> spec, Pageable pageable);

    @EntityGraph(attributePaths = {
            "deliveryOrder",
            "lines",
            "lines.lot",
            "lines.lot.product",
            "lines.sourceItem",
            "lines.sourceShelf",
            "lines.targetShelf"
    })
    @Query("SELECT t FROM TaskEntity t WHERE t.id = :id")
    Optional<TaskEntity> findByIdWithDetails(@Param("id") Long id);

    List<TaskEntity> findByStatus(TaskStatus status);

    long countByStatusIn(Collection<TaskStatus> statuses);

    List<TaskEntity> findByStatusAndPriority(TaskStatus status, int priority);

    List<TaskEntity> findByAssignedToAndStatus(Long assignedTo, TaskStatus status);

    List<TaskEntity> findByAssignedToOrderByPriorityAscCreatedAtAsc(Long assignedTo);

    List<TaskEntity> findByDeliveryOrderId(Long deliveryOrderId);

    List<TaskEntity> findByTaskType(TaskType taskType);
}

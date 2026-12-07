package hu.unideb.inf.backend.repository;

import hu.unideb.inf.backend.model.entity.TaskLineEntity;
import hu.unideb.inf.core.enums.TaskStatus;
import hu.unideb.inf.core.enums.TaskType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface TaskLineRepository extends JpaRepository<TaskLineEntity, Long> {

    Optional<TaskLineEntity> findByTaskIdAndLineNo(Long taskId, int lineNo);

    List<TaskLineEntity> findByTaskId(Long taskId);

    @EntityGraph(attributePaths = {"lot", "lot.product", "sourceItem", "sourceShelf", "targetShelf"})
    List<TaskLineEntity> findByTaskIdInOrderByTaskIdAscLineNoAsc(Collection<Long> taskIds);

    @Query("""
            SELECT CASE WHEN COUNT(tl) > 0 THEN true ELSE false END
            FROM TaskLineEntity tl
            WHERE tl.task.taskType = :taskType
              AND tl.task.status IN :statuses
              AND tl.task.id <> :excludeTaskId
              AND tl.sourceItem.id = :sourceItemId
            """)
    boolean existsOpenTaskLineForSourceItem(
            @Param("taskType") TaskType taskType,
            @Param("statuses") Collection<TaskStatus> statuses,
            @Param("excludeTaskId") Long excludeTaskId,
            @Param("sourceItemId") Long sourceItemId
    );
}

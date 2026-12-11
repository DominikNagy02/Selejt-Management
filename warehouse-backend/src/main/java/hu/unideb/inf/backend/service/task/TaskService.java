package hu.unideb.inf.backend.service.task;

import hu.unideb.inf.core.dto.PageResponse;
import hu.unideb.inf.core.dto.TaskCompleteRequest;
import hu.unideb.inf.core.dto.TaskCreateRequest;
import hu.unideb.inf.core.dto.TaskResponse;
import hu.unideb.inf.core.enums.Role;
import hu.unideb.inf.core.enums.TaskStatus;
import hu.unideb.inf.core.enums.TaskType;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.util.Objects;

@Service
public class TaskService {

    private final TaskQueryService taskQueryService;
    private final TaskCreationService taskCreationService;
    private final TaskExecutionService taskExecutionService;

    public TaskService(
            TaskQueryService taskQueryService,
            TaskCreationService taskCreationService,
            TaskExecutionService taskExecutionService
    ) {
        this.taskQueryService = Objects.requireNonNull(taskQueryService, "taskQueryService must not be null");
        this.taskCreationService = Objects.requireNonNull(taskCreationService, "taskCreationService must not be null");
        this.taskExecutionService = Objects.requireNonNull(
                taskExecutionService,
                "taskExecutionService must not be null"
        );
    }

    public PageResponse<TaskResponse> findAll(
            TaskStatus status,
            TaskType taskType,
            Long deliveryOrderId,
            Long assignedTo,
            Pageable pageable
    ) {
        return taskQueryService.findAll(status, taskType, deliveryOrderId, assignedTo, pageable);
    }

    public PageResponse<TaskResponse> findMyTasks(Long workerId, TaskStatus status, Pageable pageable) {
        return taskQueryService.findMyTasks(workerId, status, pageable);
    }

    public TaskResponse findById(Long id) {
        return taskQueryService.findById(id);
    }

    public TaskResponse create(TaskCreateRequest request, Long createdBy) {
        return taskCreationService.create(request, createdBy);
    }

    public TaskResponse accept(Long taskId, Long workerId) {
        return taskExecutionService.accept(taskId, workerId);
    }

    public TaskResponse complete(Long taskId, TaskCompleteRequest request, Long actorId, Role actorRole) {
        return taskExecutionService.complete(taskId, request, actorId, actorRole);
    }

    public TaskResponse cancel(Long taskId, String reason, Long actorId, Role actorRole) {
        return taskExecutionService.cancel(taskId, reason, actorId, actorRole);
    }
}

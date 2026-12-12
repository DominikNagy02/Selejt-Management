package hu.unideb.inf.backend.service.task;

import hu.unideb.inf.backend.model.entity.DeliveryOrderEntity;
import hu.unideb.inf.backend.model.entity.InventoryItemEntity;
import hu.unideb.inf.backend.model.entity.ProductEntity;
import hu.unideb.inf.backend.model.entity.ShelfEntity;
import hu.unideb.inf.backend.model.entity.TaskEntity;
import hu.unideb.inf.backend.model.entity.TaskLineEntity;
import hu.unideb.inf.backend.repository.TaskLineRepository;
import hu.unideb.inf.backend.repository.TaskRepository;
import hu.unideb.inf.backend.service.audit.AuditService;
import hu.unideb.inf.backend.service.masterdata.PageMapper;
import hu.unideb.inf.core.dto.PageResponse;
import hu.unideb.inf.core.dto.TaskLineResponse;
import hu.unideb.inf.core.dto.TaskResponse;
import hu.unideb.inf.core.enums.TaskStatus;
import hu.unideb.inf.core.enums.TaskType;
import hu.unideb.inf.core.exception.ResourceNotFoundException;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@Transactional(readOnly = true)
public class TaskQueryService {

    private static final String RESOURCE_TYPE = "Task";
    private static final Sort MY_TASKS_DEFAULT_SORT = Sort.by(
            Sort.Order.asc("priority"),
            Sort.Order.asc("createdAt")
    );
    static final List<TaskStatus> OPEN_TASK_STATUSES = List.of(
            TaskStatus.PENDING,
            TaskStatus.IN_PROGRESS
    );

    private final TaskRepository taskRepository;
    private final TaskLineRepository taskLineRepository;
    private final AuditService auditService;

    public TaskQueryService(
            TaskRepository taskRepository,
            TaskLineRepository taskLineRepository,
            AuditService auditService
    ) {
        this.taskRepository = Objects.requireNonNull(taskRepository, "taskRepository must not be null");
        this.taskLineRepository = Objects.requireNonNull(taskLineRepository, "taskLineRepository must not be null");
        this.auditService = Objects.requireNonNull(auditService, "auditService must not be null");
    }

    public PageResponse<TaskResponse> findAll(
            TaskStatus status,
            TaskType taskType,
            Long deliveryOrderId,
            Long assignedTo,
            Pageable pageable
    ) {
        Specification<TaskEntity> spec = buildTaskSpecification(status, taskType, deliveryOrderId, assignedTo);
        if (pageable != null && pageable.isPaged()) {
            Page<TaskEntity> page = taskRepository.findAll(spec, pageable);
            Map<Long, List<TaskLineEntity>> linesByTaskId = loadLinesByTaskId(page.getContent());
            Map<Long, String> usernames = loadUsernames(page.getContent());
            return PageMapper.fromPage(page.map(task -> toResponse(
                    task,
                    linesByTaskId.getOrDefault(task.getId(), List.of()),
                    usernames
            )));
        }

        List<TaskEntity> tasks = taskRepository.findAll(spec);
        return PageMapper.paginate(toResponses(tasks), pageable);
    }

    public PageResponse<TaskResponse> findMyTasks(Long workerId, TaskStatus status, Pageable pageable) {
        Objects.requireNonNull(workerId, "workerId must not be null");
        Specification<TaskEntity> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("assignedTo"), workerId));
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            } else {
                predicates.add(root.get("status").in(OPEN_TASK_STATUSES));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        if (pageable != null && pageable.isPaged()) {
            Pageable effective = pageable.getSort().isSorted()
                    ? pageable
                    : PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), MY_TASKS_DEFAULT_SORT);
            Page<TaskEntity> page = taskRepository.findAll(spec, effective);
            Map<Long, List<TaskLineEntity>> linesByTaskId = loadLinesByTaskId(page.getContent());
            Map<Long, String> usernames = loadUsernames(page.getContent());
            return PageMapper.fromPage(page.map(task -> toResponse(
                    task,
                    linesByTaskId.getOrDefault(task.getId(), List.of()),
                    usernames
            )));
        }

        List<TaskEntity> tasks = taskRepository.findAll(spec, MY_TASKS_DEFAULT_SORT);
        return PageMapper.paginate(toResponses(tasks), pageable);
    }

    public TaskResponse findById(Long id) {
        return toResponse(getTaskOrThrow(id));
    }

    public TaskEntity getTaskOrThrow(Long id) {
        Objects.requireNonNull(id, "id must not be null");
        return taskRepository.findByIdWithDetails(id)
                .orElseThrow(() -> ResourceNotFoundException.of(RESOURCE_TYPE, id));
    }

    public TaskResponse toResponse(TaskEntity task) {
        return toResponse(task, task.getLines(), loadUsernames(List.of(task)));
    }

    public List<TaskResponse> toResponses(List<TaskEntity> tasks) {
        Map<Long, List<TaskLineEntity>> linesByTaskId = loadLinesByTaskId(tasks);
        Map<Long, String> usernames = loadUsernames(tasks);
        return tasks.stream()
                .map(task -> toResponse(
                        task,
                        linesByTaskId.getOrDefault(task.getId(), List.of()),
                        usernames
                ))
                .toList();
    }

    public TaskResponse toResponse(TaskEntity task, List<TaskLineEntity> lines, Map<Long, String> usernames) {
        List<TaskLineResponse> lineResponses = lines.stream()
                .map(this::toLineResponse)
                .toList();
        TaskLineEntity firstLine = lines.isEmpty() ? null : lines.get(0);
        ProductEntity product = firstLine != null ? firstLine.getLot().getProduct() : null;
        InventoryItemEntity sourceItem = firstLine != null ? firstLine.getSourceItem() : null;
        ShelfEntity sourceShelf = firstLine != null ? firstLine.getSourceShelf() : null;
        ShelfEntity targetShelf = firstLine != null ? firstLine.getTargetShelf() : null;
        int totalQuantity = lines.stream().mapToInt(TaskLineEntity::getQuantity).sum();
        DeliveryOrderEntity order = task.getDeliveryOrder();

        return new TaskResponse(
                task.getId(),
                task.getTaskType(),
                task.getStatus(),
                task.getPriority(),
                product != null ? product.getId() : null,
                product != null ? product.getSku() : null,
                sourceItem != null ? sourceItem.getId() : null,
                sourceShelf != null ? sourceShelf.getId() : null,
                sourceShelf != null ? sourceShelf.getCode() : null,
                firstLine != null ? firstLine.getSourceTierLevel() : null,
                targetShelf != null ? targetShelf.getId() : null,
                targetShelf != null ? targetShelf.getCode() : null,
                firstLine != null ? firstLine.getTargetTierLevel() : null,
                totalQuantity,
                order != null ? order.getId() : null,
                order != null ? order.getDoNumber() : null,
                task.getAssignedTo(),
                task.getAssignedTo() != null ? usernames.get(task.getAssignedTo()) : null,
                task.getCreatedBy(),
                task.getCreatedBy() != null ? usernames.get(task.getCreatedBy()) : null,
                task.getNote(),
                lineResponses,
                task.getCreatedAt(),
                task.getStartedAt(),
                task.getCompletedAt(),
                resolveUpdatedAt(task)
        );
    }

    public Map<Long, List<TaskLineEntity>> loadLinesByTaskId(List<TaskEntity> tasks) {
        if (tasks.isEmpty()) {
            return Map.of();
        }
        List<Long> taskIds = tasks.stream().map(TaskEntity::getId).toList();
        Map<Long, List<TaskLineEntity>> grouped = new HashMap<>();
        for (TaskLineEntity line : taskLineRepository.findByTaskIdInOrderByTaskIdAscLineNoAsc(taskIds)) {
            grouped.computeIfAbsent(line.getTask().getId(), key -> new ArrayList<>()).add(line);
        }
        return grouped;
    }

    public Map<Long, String> loadUsernames(List<TaskEntity> tasks) {
        List<Long> userIds = new ArrayList<>(tasks.size() * 2);
        for (TaskEntity task : tasks) {
            userIds.add(task.getCreatedBy());
            userIds.add(task.getAssignedTo());
        }
        return auditService.loadUsernames(userIds);
    }

    private Specification<TaskEntity> buildTaskSpecification(
            TaskStatus status,
            TaskType taskType,
            Long deliveryOrderId,
            Long assignedTo
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }
            if (taskType != null) {
                predicates.add(cb.equal(root.get("taskType"), taskType));
            }
            if (deliveryOrderId != null) {
                predicates.add(cb.equal(root.get("deliveryOrder").get("id"), deliveryOrderId));
            }
            if (assignedTo != null) {
                predicates.add(cb.equal(root.get("assignedTo"), assignedTo));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private Instant resolveUpdatedAt(TaskEntity task) {
        if (task.getCompletedAt() != null) {
            return task.getCompletedAt();
        }
        if (task.getCancelledAt() != null) {
            return task.getCancelledAt();
        }
        if (task.getStartedAt() != null) {
            return task.getStartedAt();
        }
        return task.getCreatedAt();
    }

    private TaskLineResponse toLineResponse(TaskLineEntity line) {
        ShelfEntity sourceShelf = line.getSourceShelf();
        ShelfEntity targetShelf = line.getTargetShelf();
        return new TaskLineResponse(
                line.getId(),
                line.getSourceItem() != null ? line.getSourceItem().getId() : null,
                line.getLot().getId(),
                line.getLot().getLotNumber(),
                sourceShelf != null ? sourceShelf.getId() : null,
                sourceShelf != null ? sourceShelf.getCode() : null,
                line.getSourceTierLevel(),
                targetShelf != null ? targetShelf.getId() : null,
                targetShelf != null ? targetShelf.getCode() : null,
                line.getTargetTierLevel(),
                line.getQuantity(),
                line.getConfirmedQuantity()
        );
    }
}

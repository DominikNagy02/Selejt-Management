package hu.unideb.inf.backend.controller;

import hu.unideb.inf.backend.security.AuthenticatedUserProvider;
import hu.unideb.inf.backend.security.AuthenticatedUserProvider.AuthenticatedActor;
import hu.unideb.inf.backend.service.task.TaskService;
import hu.unideb.inf.core.dto.CancelRequest;
import hu.unideb.inf.core.dto.PageResponse;
import hu.unideb.inf.core.dto.TaskCompleteRequest;
import hu.unideb.inf.core.dto.TaskCreateRequest;
import hu.unideb.inf.core.dto.TaskResponse;
import hu.unideb.inf.core.enums.TaskStatus;
import hu.unideb.inf.core.enums.TaskType;
import jakarta.validation.Valid;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Objects;

@RestController
@RequestMapping("/api/v1/tasks")
public class TaskController {

    private final TaskService taskService;
    private final AuthenticatedUserProvider authenticatedUserProvider;

    public TaskController(
            TaskService taskService,
            AuthenticatedUserProvider authenticatedUserProvider
    ) {
        this.taskService = Objects.requireNonNull(taskService, "taskService must not be null");
        this.authenticatedUserProvider = Objects.requireNonNull(
                authenticatedUserProvider,
                "authenticatedUserProvider must not be null"
        );
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public PageResponse<TaskResponse> findAll(
            @RequestParam(name = "status", required = false) TaskStatus status,
            @RequestParam(name = "taskType", required = false) TaskType taskType,
            @RequestParam(name = "deliveryOrderId", required = false) Long deliveryOrderId,
            @RequestParam(name = "assignedTo", required = false) Long assignedTo,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return taskService.findAll(status, taskType, deliveryOrderId, assignedTo, pageable);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public TaskResponse create(@Valid @RequestBody TaskCreateRequest request) {
        AuthenticatedActor actor = authenticatedUserProvider.requireCurrentActor();
        return taskService.create(request, actor.userId());
    }

    @GetMapping("/my-tasks")
    @PreAuthorize("hasAnyRole('ADMIN', 'WORKER')")
    public PageResponse<TaskResponse> findMyTasks(
            @RequestParam(name = "status", required = false) TaskStatus status,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        AuthenticatedActor actor = authenticatedUserProvider.requireCurrentActor();
        return taskService.findMyTasks(actor.userId(), status, pageable);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER', 'WORKER')")
    public TaskResponse findById(@PathVariable("id") Long id) {
        return taskService.findById(id);
    }

    @PostMapping("/{id}/accept")
    @PreAuthorize("hasAnyRole('ADMIN', 'WORKER')")
    public TaskResponse accept(@PathVariable("id") Long id) {
        AuthenticatedActor actor = authenticatedUserProvider.requireCurrentActor();
        return taskService.accept(id, actor.userId());
    }

    @PostMapping("/{id}/complete")
    @PreAuthorize("hasAnyRole('ADMIN', 'WORKER')")
    public TaskResponse complete(
            @PathVariable("id") Long id,
            @Valid @RequestBody TaskCompleteRequest request
    ) {
        AuthenticatedActor actor = authenticatedUserProvider.requireCurrentActor();
        return taskService.complete(id, request, actor.userId(), actor.role());
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER', 'WORKER')")
    public TaskResponse cancel(
            @PathVariable("id") Long id,
            @RequestParam(name = "reason", required = false) String reason,
            @Valid @RequestBody(required = false) CancelRequest body
    ) {
        AuthenticatedActor actor = authenticatedUserProvider.requireCurrentActor();
        return taskService.cancel(id, CancelRequest.resolveReason(reason, body), actor.userId(), actor.role());
    }
}

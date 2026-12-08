package hu.unideb.inf.backend.service.task;

import hu.unideb.inf.backend.model.entity.DeliveryOrderEntity;
import hu.unideb.inf.backend.model.entity.DeliveryOrderLineEntity;
import hu.unideb.inf.backend.model.entity.InventoryItemEntity;
import hu.unideb.inf.backend.model.entity.LotEntity;
import hu.unideb.inf.backend.model.entity.ProductEntity;
import hu.unideb.inf.backend.model.entity.ShelfEntity;
import hu.unideb.inf.backend.model.entity.StockReservationEntity;
import hu.unideb.inf.backend.model.entity.TaskEntity;
import hu.unideb.inf.backend.model.entity.TaskLineEntity;
import hu.unideb.inf.backend.repository.DeliveryOrderRepository;
import hu.unideb.inf.backend.repository.InventoryItemRepository;
import hu.unideb.inf.backend.repository.LotRepository;
import hu.unideb.inf.backend.repository.ProductRepository;
import hu.unideb.inf.backend.repository.ShelfRepository;
import hu.unideb.inf.backend.repository.StockReservationRepository;
import hu.unideb.inf.backend.repository.TaskLineRepository;
import hu.unideb.inf.backend.repository.TaskRepository;
import hu.unideb.inf.backend.service.audit.AuditService;
import hu.unideb.inf.backend.service.audit.StockMovementCommand;
import hu.unideb.inf.backend.service.capacity.CapacityValidator;
import hu.unideb.inf.backend.service.inventory.InventoryService;
import hu.unideb.inf.backend.service.masterdata.PageMapper;
import hu.unideb.inf.backend.service.reservation.ReservationCommand;
import hu.unideb.inf.backend.service.reservation.StockReservationService;
import hu.unideb.inf.core.dto.InboundRequest;
import hu.unideb.inf.core.dto.InboundResponse;
import hu.unideb.inf.core.dto.PageResponse;
import hu.unideb.inf.core.dto.ScrapRequest;
import hu.unideb.inf.core.dto.TaskCompleteRequest;
import hu.unideb.inf.core.dto.TaskCreateRequest;
import hu.unideb.inf.core.dto.TaskLineRequest;
import hu.unideb.inf.core.dto.TaskLineResponse;
import hu.unideb.inf.core.dto.TaskResponse;
import hu.unideb.inf.core.dto.TransferRequest;
import hu.unideb.inf.core.enums.DeliveryOrderStatus;
import hu.unideb.inf.core.enums.ReservationStatus;
import hu.unideb.inf.core.enums.ReservationType;
import hu.unideb.inf.core.enums.Role;
import hu.unideb.inf.core.enums.TaskStatus;
import hu.unideb.inf.core.enums.TaskType;
import hu.unideb.inf.core.exception.ForbiddenOperationException;
import hu.unideb.inf.core.exception.InvalidTransferException;
import hu.unideb.inf.core.exception.ReservationConflictException;
import hu.unideb.inf.core.exception.ResourceNotFoundException;
import hu.unideb.inf.core.exception.ZoneMismatchException;
import hu.unideb.inf.shared.schemas.ValidationConstants;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@Transactional(readOnly = true)
public class TaskService {

    private static final String RESOURCE_TYPE = "Task";
    private static final Sort MY_TASKS_DEFAULT_SORT = Sort.by(
            Sort.Order.asc("priority"),
            Sort.Order.asc("createdAt")
    );
    private static final List<TaskStatus> OPEN_TASK_STATUSES = List.of(
            TaskStatus.PENDING,
            TaskStatus.IN_PROGRESS
    );

    private final TaskRepository taskRepository;
    private final TaskLineRepository taskLineRepository;
    private final DeliveryOrderRepository deliveryOrderRepository;
    private final ProductRepository productRepository;
    private final InventoryItemRepository inventoryItemRepository;
    private final LotRepository lotRepository;
    private final ShelfRepository shelfRepository;
    private final StockReservationRepository stockReservationRepository;
    private final StockReservationService stockReservationService;
    private final TaskStateMachine taskStateMachine;
    private final InventoryService inventoryService;
    private final CapacityValidator capacityValidator;
    private final AuditService auditService;
    private final Clock clock;

    public TaskService(
            TaskRepository taskRepository,
            TaskLineRepository taskLineRepository,
            DeliveryOrderRepository deliveryOrderRepository,
            ProductRepository productRepository,
            InventoryItemRepository inventoryItemRepository,
            LotRepository lotRepository,
            ShelfRepository shelfRepository,
            StockReservationRepository stockReservationRepository,
            StockReservationService stockReservationService,
            TaskStateMachine taskStateMachine,
            InventoryService inventoryService,
            CapacityValidator capacityValidator,
            AuditService auditService,
            Clock clock
    ) {
        this.taskRepository = Objects.requireNonNull(taskRepository, "taskRepository must not be null");
        this.taskLineRepository = Objects.requireNonNull(taskLineRepository, "taskLineRepository must not be null");
        this.deliveryOrderRepository = Objects.requireNonNull(
                deliveryOrderRepository,
                "deliveryOrderRepository must not be null"
        );
        this.productRepository = Objects.requireNonNull(productRepository, "productRepository must not be null");
        this.inventoryItemRepository = Objects.requireNonNull(
                inventoryItemRepository,
                "inventoryItemRepository must not be null"
        );
        this.lotRepository = Objects.requireNonNull(lotRepository, "lotRepository must not be null");
        this.shelfRepository = Objects.requireNonNull(shelfRepository, "shelfRepository must not be null");
        this.stockReservationRepository = Objects.requireNonNull(
                stockReservationRepository,
                "stockReservationRepository must not be null"
        );
        this.stockReservationService = Objects.requireNonNull(
                stockReservationService,
                "stockReservationService must not be null"
        );
        this.taskStateMachine = Objects.requireNonNull(taskStateMachine, "taskStateMachine must not be null");
        this.inventoryService = Objects.requireNonNull(inventoryService, "inventoryService must not be null");
        this.capacityValidator = Objects.requireNonNull(capacityValidator, "capacityValidator must not be null");
        this.auditService = Objects.requireNonNull(auditService, "auditService must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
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
            Map<Long, String> usernames = loadTaskUsernames(page.getContent());
            return PageMapper.fromPage(page.map(task -> toResponse(
                    task,
                    linesByTaskId.getOrDefault(task.getId(), List.of()),
                    usernames
            )));
        }

        List<TaskEntity> tasks = taskRepository.findAll(spec);
        Map<Long, List<TaskLineEntity>> linesByTaskId = loadLinesByTaskId(tasks);
        Map<Long, String> usernames = loadTaskUsernames(tasks);
        List<TaskResponse> items = tasks.stream()
                .map(task -> toResponse(
                        task,
                        linesByTaskId.getOrDefault(task.getId(), List.of()),
                        usernames
                ))
                .toList();
        return PageMapper.paginate(items, pageable);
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
            Map<Long, String> usernames = loadTaskUsernames(page.getContent());
            return PageMapper.fromPage(page.map(task -> toResponse(
                    task,
                    linesByTaskId.getOrDefault(task.getId(), List.of()),
                    usernames
            )));
        }

        List<TaskEntity> tasks = taskRepository.findAll(spec, MY_TASKS_DEFAULT_SORT);
        Map<Long, List<TaskLineEntity>> linesByTaskId = loadLinesByTaskId(tasks);
        Map<Long, String> usernames = loadTaskUsernames(tasks);
        List<TaskResponse> items = tasks.stream()
                .map(task -> toResponse(
                        task,
                        linesByTaskId.getOrDefault(task.getId(), List.of()),
                        usernames
                ))
                .toList();
        return PageMapper.paginate(items, pageable);
    }

    public TaskResponse findById(Long id) {
        return toResponse(getTaskOrThrow(id));
    }

    @Transactional
    public TaskResponse create(TaskCreateRequest request, Long createdBy) {
        Objects.requireNonNull(request, "request must not be null");
        Objects.requireNonNull(createdBy, "createdBy must not be null");

        ProductEntity product = productRepository.findById(request.productId())
                .filter(ProductEntity::isActive)
                .orElseThrow(() -> ResourceNotFoundException.of("Product", request.productId()));

        int priority = request.priority() != null ? request.priority() : ValidationConstants.DEFAULT_PRIORITY;
        DeliveryOrderEntity deliveryOrder = resolveDeliveryOrder(request);

        TaskEntity task = new TaskEntity(
                request.taskType(),
                TaskStatus.PENDING,
                priority,
                deliveryOrder,
                createdBy,
                request.assignedToId(),
                request.note()
        );
        task.setCreatedAt(Instant.now(clock));
        task = taskRepository.saveAndFlush(task);

        switch (request.taskType()) {
            case PICKING -> createPickingLines(task, product, deliveryOrder, request.quantity(), createdBy);
            case TRANSFER -> createTransferLines(task, product, request, createdBy);
            case PUTAWAY -> createPutawayLines(task, product, request);
            case SCRAP -> createScrapLines(task, product, request);
        }

        TaskEntity saved = taskRepository.saveAndFlush(task);
        auditService.recordEvent(
                "TASK",
                saved.getId(),
                "CREATED",
                "type=" + saved.getTaskType() + ", priority=" + saved.getPriority(),
                createdBy
        );
        return toResponse(saved);
    }

    @Transactional
    public TaskResponse accept(Long taskId, Long workerId) {
        Objects.requireNonNull(workerId, "workerId must not be null");
        TaskEntity task = getTaskOrThrow(taskId);
        taskStateMachine.transition(taskId, task.getStatus(), TaskStatus.IN_PROGRESS);
        if (task.getAssignedTo() != null && !task.getAssignedTo().equals(workerId)) {
            throw new ForbiddenOperationException("A feladat már másik raktároshoz van hozzárendelve.");
        }

        task.setAssignedTo(workerId);
        task.setStatus(TaskStatus.IN_PROGRESS);
        task.setStartedAt(Instant.now(clock));
        TaskEntity saved = taskRepository.saveAndFlush(task);
        auditService.recordEvent("TASK", saved.getId(), "ACCEPTED", "assignedTo=" + workerId, workerId);
        return toResponse(saved);
    }

    @Transactional
    public TaskResponse complete(Long taskId, TaskCompleteRequest request, Long actorId, Role actorRole) {
        Objects.requireNonNull(request, "request must not be null");
        Objects.requireNonNull(actorId, "actorId must not be null");
        TaskEntity task = getTaskOrThrow(taskId);
        if (actorRole == Role.WORKER && !Objects.equals(task.getAssignedTo(), actorId)) {
            throw new ForbiddenOperationException("Csak a feladathoz kijelölt raktáros zárhatja le a feladatot.");
        }

        taskStateMachine.transition(taskId, task.getStatus(), TaskStatus.COMPLETED);
        verifyScannedShelfCode(task, request.scannedShelfCode().trim());

        for (TaskLineEntity line : task.getLines()) {
            switch (task.getTaskType()) {
                case PICKING -> completePickingLine(task, line, request.note(), actorId);
                case TRANSFER -> completeTransferLine(task, line, request.note(), actorId);
                case SCRAP -> completeScrapLine(task, line, request.note(), actorId);
                case PUTAWAY -> completePutawayLine(task, line, actorId);
            }
            taskLineRepository.saveAndFlush(line);
        }

        updateDeliveryOrderIfPicked(task.getDeliveryOrder());

        task.setStatus(TaskStatus.COMPLETED);
        task.setCompletedAt(Instant.now(clock));
        if (request.note() != null && !request.note().isBlank()) {
            task.setNote(request.note().trim());
        }
        TaskEntity saved = taskRepository.saveAndFlush(task);
        auditService.recordEvent(
                "TASK",
                saved.getId(),
                "COMPLETED",
                "type=" + saved.getTaskType() + ", shelf=" + request.scannedShelfCode().trim(),
                actorId
        );
        return toResponse(saved);
    }

    @Transactional
    public TaskResponse cancel(Long taskId, String reason, Long actorId, Role actorRole) {
        Objects.requireNonNull(actorId, "actorId must not be null");
        String normalizedReason = reason != null && !reason.isBlank() ? reason.trim() : null;
        if (normalizedReason != null && normalizedReason.length() > ValidationConstants.REASON_MAX_LENGTH) {
            throw new IllegalArgumentException(
                    "A megszakítás indoklása legfeljebb "
                            + ValidationConstants.REASON_MAX_LENGTH
                            + " karakter lehet."
            );
        }
        TaskEntity task = getTaskOrThrow(taskId);
        if (actorRole == Role.WORKER) {
            if (task.getStatus() != TaskStatus.IN_PROGRESS || !Objects.equals(task.getAssignedTo(), actorId)) {
                throw new ForbiddenOperationException(
                        "Raktáros csak saját, folyamatban lévő (IN_PROGRESS) feladatot szakíthat meg."
                );
            }
            if (normalizedReason == null) {
                throw new IllegalArgumentException("Raktárosi megszakításhoz indoklás megadása kötelező.");
            }
        }

        taskStateMachine.transition(taskId, task.getStatus(), TaskStatus.CANCELLED);
        for (TaskLineEntity line : task.getLines()) {
            releaseActiveLineReservations(line);
        }

        task.setStatus(TaskStatus.CANCELLED);
        task.setCancelReason(normalizedReason);
        task.setCancelledAt(Instant.now(clock));
        TaskEntity saved = taskRepository.saveAndFlush(task);
        auditService.recordEvent("TASK", saved.getId(), "CANCELLED", saved.getCancelReason(), actorId);
        return toResponse(saved);
    }

    private void verifyScannedShelfCode(TaskEntity task, String scannedShelfCode) {
        boolean matched = task.getLines().stream()
                .map(line -> expectedShelfForCompletion(task.getTaskType(), line))
                .filter(Objects::nonNull)
                .anyMatch(shelf -> shelf.getCode().equalsIgnoreCase(scannedShelfCode));
        if (!matched) {
            throw new IllegalArgumentException(
                    "A beolvasott polckód (" + scannedShelfCode + ") nem egyezik a feladat polcával."
            );
        }
    }

    private ShelfEntity expectedShelfForCompletion(TaskType taskType, TaskLineEntity line) {
        return (taskType == TaskType.PICKING || taskType == TaskType.SCRAP)
                ? line.getSourceShelf()
                : line.getTargetShelf();
    }

    private void completePickingLine(TaskEntity task, TaskLineEntity line, String note, Long actorId) {
        int consumedQuantity = 0;
        for (StockReservationEntity reservation : stockReservationRepository.findByTaskLineId(line.getId())) {
            if (reservation.getStatus() == ReservationStatus.ACTIVE) {
                stockReservationService.consume(reservation.getId());
                consumedQuantity += reservation.getQuantity();
            }
        }
        if (consumedQuantity < line.getQuantity()) {
            Long itemId = line.getSourceItem() != null ? line.getSourceItem().getId() : line.getId();
            throw new ReservationConflictException(itemId, line.getQuantity(), consumedQuantity);
        }
        line.setConfirmedQuantity(line.getQuantity());
        DeliveryOrderLineEntity doLine = line.getDeliveryOrderLine();
        if (doLine != null) {
            doLine.setPickedQuantity(Math.min(doLine.getQuantity(), doLine.getPickedQuantity() + line.getQuantity()));
        }
        auditService.recordMovement(StockMovementCommand.picking(
                line.getLot(),
                line.getSourceItem(),
                line.getSourceShelf(),
                line.getSourceTierLevel(),
                line.getQuantity(),
                note,
                task,
                task.getDeliveryOrder(),
                actorId
        ));
    }

    private void completeTransferLine(TaskEntity task, TaskLineEntity line, String note, Long actorId) {
        releaseActiveLineReservations(line);

        InventoryItemEntity sourceItem = inventoryItemRepository.findById(line.getSourceItem().getId())
                .orElseThrow(() -> ResourceNotFoundException.of("InventoryItem", line.getSourceItem().getId()));

        List<StockReservationEntity> otherActiveReservations = List.of();
        int reboundQty = 0;
        if (line.getQuantity() == sourceItem.getQuantity() && sourceItem.getReservedQuantity() > 0) {
            List<StockReservationEntity> allActive = stockReservationRepository.findByInventoryItemIdAndStatus(
                    sourceItem.getId(),
                    ReservationStatus.ACTIVE
            );
            boolean allPicking = allActive.stream()
                    .allMatch(res -> res.getReservationType() == ReservationType.PICKING);
            if (!allPicking) {
                throw new ReservationConflictException(
                        sourceItem.getId(),
                        line.getQuantity(),
                        stockReservationService.availableQuantity(sourceItem)
                );
            }
            otherActiveReservations = allActive;
            reboundQty = otherActiveReservations.stream().mapToInt(StockReservationEntity::getQuantity).sum();
            sourceItem.setReservedQuantity(Math.max(0, sourceItem.getReservedQuantity() - reboundQty));
            inventoryItemRepository.saveAndFlush(sourceItem);
        }

        InboundResponse moved = inventoryService.transfer(new TransferRequest(
                sourceItem.getId(),
                line.getSourceShelf().getId(),
                defaultTier(line.getSourceTierLevel()),
                line.getTargetShelf().getId(),
                defaultTier(line.getTargetTierLevel()),
                line.getQuantity(),
                note
        ), actorId, task);

        if (!otherActiveReservations.isEmpty()) {
            InventoryItemEntity targetItem = inventoryItemRepository.findById(moved.inventoryItemId())
                    .orElseThrow(() -> ResourceNotFoundException.of("InventoryItem", moved.inventoryItemId()));
            targetItem.setReservedQuantity(targetItem.getReservedQuantity() + reboundQty);
            inventoryItemRepository.saveAndFlush(targetItem);
            for (StockReservationEntity reservation : otherActiveReservations) {
                reservation.setInventoryItem(targetItem);
                stockReservationRepository.saveAndFlush(reservation);
                TaskLineEntity reboundLine = reservation.getTaskLine();
                if (reboundLine != null) {
                    reboundLine.setSourceItem(targetItem);
                    reboundLine.setSourceShelf(targetItem.getShelf());
                    reboundLine.setSourceTierLevel(targetItem.getTierLevel());
                    taskLineRepository.saveAndFlush(reboundLine);
                }
            }
        }

        line.setConfirmedQuantity(line.getQuantity());
    }

    private void completeScrapLine(TaskEntity task, TaskLineEntity line, String note, Long actorId) {
        releaseActiveLineReservations(line);
        String reason = note != null && !note.isBlank() ? note.trim() : "Selejtezési feladat lezárva";
        inventoryService.scrap(new ScrapRequest(line.getSourceItem().getId(), line.getQuantity(), reason), actorId, task);
        line.setConfirmedQuantity(line.getQuantity());
    }

    private void completePutawayLine(TaskEntity task, TaskLineEntity line, Long actorId) {
        LotEntity lot = line.getLot();
        inventoryService.receive(new InboundRequest(
                lot.getProduct().getId(),
                line.getTargetShelf().getId(),
                defaultTier(line.getTargetTierLevel()),
                lot.getLotNumber(),
                lot.getExpirationDate(),
                line.getQuantity()
        ), actorId, task);
        line.setConfirmedQuantity(line.getQuantity());
    }

    private void releaseActiveLineReservations(TaskLineEntity line) {
        for (StockReservationEntity reservation : stockReservationRepository.findByTaskLineId(line.getId())) {
            if (reservation.getStatus() == ReservationStatus.ACTIVE) {
                stockReservationService.release(reservation.getId());
            }
        }
    }

    private void updateDeliveryOrderIfPicked(DeliveryOrderEntity order) {
        if (order == null || order.getLines().isEmpty()) {
            return;
        }
        boolean allPicked = order.getLines().stream()
                .allMatch(line -> line.getPickedQuantity() >= line.getQuantity());
        if (allPicked) {
            order.setStatus(DeliveryOrderStatus.PICKED);
            deliveryOrderRepository.saveAndFlush(order);
        }
    }

    private DeliveryOrderEntity resolveDeliveryOrder(TaskCreateRequest request) {
        if (request.taskType() == TaskType.PICKING && request.deliveryOrderId() == null) {
            throw new IllegalArgumentException("Kigyűjtési feladathoz a deliveryOrderId megadása kötelező.");
        }
        if (request.deliveryOrderId() == null) {
            return null;
        }
        DeliveryOrderEntity order = deliveryOrderRepository.findById(request.deliveryOrderId())
                .orElseThrow(() -> ResourceNotFoundException.of("DeliveryOrder", request.deliveryOrderId()));
        if (request.taskType() == TaskType.PICKING
                && order.getStatus() != DeliveryOrderStatus.OPEN
                && order.getStatus() != DeliveryOrderStatus.IN_PICKING) {
            throw new IllegalArgumentException(
                    "A(z) " + order.getStatus() + " státuszú kiszállítási megbízáshoz nem hozható létre kigyűjtési feladat."
            );
        }
        return order;
    }

    private void createPickingLines(
            TaskEntity task,
            ProductEntity product,
            DeliveryOrderEntity deliveryOrder,
            int quantity,
            Long createdBy
    ) {
        List<DeliveryOrderLineEntity> matchingLines = deliveryOrder.getLines().stream()
                .filter(line -> line.getProduct().getId().equals(product.getId()))
                .toList();
        if (matchingLines.isEmpty()) {
            throw new IllegalArgumentException(
                    "A megadott termék (" + product.getSku()
                            + ") nem szerepel a kiszállítási megbízás tételei között."
            );
        }

        DeliveryOrderLineEntity doLine = null;
        int maxRemaining = 0;
        for (DeliveryOrderLineEntity candidate : matchingLines) {
            int activeReserved = stockReservationRepository.findByDeliveryOrderLineId(candidate.getId()).stream()
                    .filter(res -> res.getStatus() == ReservationStatus.ACTIVE)
                    .mapToInt(StockReservationEntity::getQuantity)
                    .sum();
            int remaining = Math.max(0, candidate.getQuantity() - candidate.getPickedQuantity() - activeReserved);
            maxRemaining = Math.max(maxRemaining, remaining);
            if (remaining >= quantity) {
                doLine = candidate;
                break;
            }
        }
        if (doLine == null) {
            throw new IllegalArgumentException(
                    "A kigyűjtendő mennyiség (" + quantity
                            + ") meghaladja a kiszállítási megbízás még ki nem adott mennyiségét ("
                            + maxRemaining + ")."
            );
        }

        if (deliveryOrder.getStatus() == DeliveryOrderStatus.OPEN) {
            deliveryOrder.setStatus(DeliveryOrderStatus.IN_PICKING);
            deliveryOrderRepository.saveAndFlush(deliveryOrder);
        }

        Long requestedLotId = doLine.getRequestedLot() != null ? doLine.getRequestedLot().getId() : null;
        List<StockReservationEntity> reservations = stockReservationService.reserve(
                ReservationCommand.forPicking(
                        product.getId(),
                        quantity,
                        createdBy,
                        null,
                        null,
                        doLine,
                        requestedLotId
                )
        );

        int lineNo = 1;
        for (StockReservationEntity reservation : reservations) {
            InventoryItemEntity item = reservation.getInventoryItem();
            TaskLineEntity savedLine = taskLineRepository.saveAndFlush(new TaskLineEntity(
                    task,
                    lineNo++,
                    item.getLot(),
                    item,
                    item.getShelf(),
                    item.getTierLevel(),
                    null,
                    null,
                    doLine,
                    reservation.getQuantity(),
                    0
            ));
            task.getLines().add(savedLine);
            reservation.setTaskLine(savedLine);
            stockReservationRepository.saveAndFlush(reservation);
        }
    }

    private void createTransferLines(
            TaskEntity task,
            ProductEntity product,
            TaskCreateRequest request,
            Long createdBy
    ) {
        List<TaskLineRequest> requestedLines = resolveLineRequests(request);
        int lineNo = 1;
        for (TaskLineRequest lineReq : requestedLines) {
            int targetTier = defaultTier(lineReq.toTierLevel());
            ShelfEntity targetShelf = resolveActiveShelfAndTier(lineReq.toShelfId(), targetTier, product);

            if (lineReq.inventoryId() != null) {
                InventoryItemEntity sourceItem = inventoryItemRepository.findById(lineReq.inventoryId())
                        .orElseThrow(() -> ResourceNotFoundException.of("InventoryItem", lineReq.inventoryId()));
                verifyItemMatchesProduct(sourceItem, product);
                validateTransferDestination(sourceItem, targetShelf, targetTier, product, lineReq.quantity());
                TaskLineEntity savedLine = taskLineRepository.saveAndFlush(new TaskLineEntity(
                        task,
                        lineNo++,
                        sourceItem.getLot(),
                        sourceItem,
                        sourceItem.getShelf(),
                        sourceItem.getTierLevel(),
                        targetShelf,
                        targetTier,
                        null,
                        lineReq.quantity(),
                        0
                ));
                task.getLines().add(savedLine);
                reserveForTransferLine(sourceItem, lineReq.quantity(), createdBy, savedLine);
            } else {
                List<StockReservationEntity> reservations = stockReservationService.reserve(
                        ReservationCommand.forTransfer(product.getId(), lineReq.quantity(), createdBy, null, null)
                );
                for (StockReservationEntity reservation : reservations) {
                    InventoryItemEntity sourceItem = reservation.getInventoryItem();
                    validateTransferDestination(sourceItem, targetShelf, targetTier, product, reservation.getQuantity());
                    TaskLineEntity savedLine = taskLineRepository.saveAndFlush(new TaskLineEntity(
                            task,
                            lineNo++,
                            sourceItem.getLot(),
                            sourceItem,
                            sourceItem.getShelf(),
                            sourceItem.getTierLevel(),
                            targetShelf,
                            targetTier,
                            null,
                            reservation.getQuantity(),
                            0
                    ));
                    task.getLines().add(savedLine);
                    reservation.setTaskLine(savedLine);
                    stockReservationRepository.saveAndFlush(reservation);
                }
            }
        }
    }

    private void reserveForTransferLine(
            InventoryItemEntity sourceItem,
            int requestedQuantity,
            Long createdBy,
            TaskLineEntity savedLine
    ) {
        if (requestedQuantity == sourceItem.getQuantity() && sourceItem.getReservedQuantity() > 0) {
            List<StockReservationEntity> active = stockReservationRepository.findByInventoryItemIdAndStatus(
                    sourceItem.getId(),
                    ReservationStatus.ACTIVE
            );
            boolean allPicking = active.stream()
                    .allMatch(res -> res.getReservationType() == ReservationType.PICKING);
            boolean hasOtherOpenTransfer = taskLineRepository.existsOpenTaskLineForSourceItem(
                    TaskType.TRANSFER,
                    OPEN_TASK_STATUSES,
                    savedLine.getTask().getId(),
                    sourceItem.getId()
            );
            if (!allPicking || hasOtherOpenTransfer) {
                throw new ReservationConflictException(
                        sourceItem.getId(),
                        requestedQuantity,
                        stockReservationService.availableQuantity(sourceItem)
                );
            }
            int available = stockReservationService.availableQuantity(sourceItem);
            if (available > 0) {
                stockReservationService.reserveItem(
                        sourceItem,
                        available,
                        ReservationType.TRANSFER,
                        createdBy,
                        savedLine,
                        null
                );
            }
            return;
        }

        stockReservationService.reserveItem(
                sourceItem,
                requestedQuantity,
                ReservationType.TRANSFER,
                createdBy,
                savedLine,
                null
        );
    }

    private void createPutawayLines(TaskEntity task, ProductEntity product, TaskCreateRequest request) {
        List<TaskLineRequest> requestedLines = resolveLineRequests(request);
        int lineNo = 1;
        for (TaskLineRequest lineReq : requestedLines) {
            int targetTier = defaultTier(lineReq.toTierLevel());
            ShelfEntity targetShelf = resolveActiveShelfAndTier(lineReq.toShelfId(), targetTier, product);
            LotEntity lot = resolveLot(lineReq, product);
            task.addLine(new TaskLineEntity(
                    task,
                    lineNo++,
                    lot,
                    null,
                    null,
                    null,
                    targetShelf,
                    targetTier,
                    null,
                    lineReq.quantity(),
                    0
            ));
        }
    }

    private void createScrapLines(TaskEntity task, ProductEntity product, TaskCreateRequest request) {
        List<TaskLineRequest> requestedLines = resolveLineRequests(request);
        int lineNo = 1;
        for (TaskLineRequest lineReq : requestedLines) {
            if (lineReq.inventoryId() == null) {
                throw new IllegalArgumentException("Selejtezési feladathoz az inventoryId megadása kötelező.");
            }
            InventoryItemEntity sourceItem = inventoryItemRepository.findById(lineReq.inventoryId())
                    .orElseThrow(() -> ResourceNotFoundException.of("InventoryItem", lineReq.inventoryId()));
            verifyItemMatchesProduct(sourceItem, product);
            task.addLine(new TaskLineEntity(
                    task,
                    lineNo++,
                    sourceItem.getLot(),
                    sourceItem,
                    sourceItem.getShelf(),
                    sourceItem.getTierLevel(),
                    null,
                    null,
                    null,
                    lineReq.quantity(),
                    0
            ));
        }
    }

    private void verifyItemMatchesProduct(InventoryItemEntity sourceItem, ProductEntity product) {
        if (!sourceItem.getLot().getProduct().getId().equals(product.getId())) {
            throw new IllegalArgumentException(
                    "A megadott készlettétel (#" + sourceItem.getId()
                            + ") nem a kiválasztott termékhez (" + product.getSku() + ") tartozik."
            );
        }
    }

    private void validateTransferDestination(
            InventoryItemEntity sourceItem,
            ShelfEntity targetShelf,
            int targetTier,
            ProductEntity product,
            int quantity
    ) {
        ShelfEntity sourceShelf = sourceItem.getShelf();
        boolean sameShelf = sourceShelf.getId().equals(targetShelf.getId());
        if (sameShelf && sourceItem.getTierLevel() == targetTier) {
            throw InvalidTransferException.sameLocation(sourceShelf.getCode(), targetTier);
        }
        if (!sameShelf) {
            capacityValidator.validate(targetShelf.toShelfLoad(), product.toItemSize(), quantity);
        }
    }

    private List<TaskLineRequest> resolveLineRequests(TaskCreateRequest request) {
        if (request.lines() != null && !request.lines().isEmpty()) {
            return request.lines();
        }
        return List.of(new TaskLineRequest(
                request.inventoryId(),
                null,
                request.fromShelfId(),
                request.fromTierLevel(),
                request.toShelfId(),
                request.toTierLevel(),
                request.quantity()
        ));
    }

    private ShelfEntity resolveActiveShelfAndTier(Long shelfId, int tierLevel, ProductEntity product) {
        if (shelfId == null) {
            throw new IllegalArgumentException("A célpolc (toShelfId) megadása kötelező.");
        }
        ShelfEntity shelf = shelfRepository.findById(shelfId)
                .filter(s -> s.isActive() && s.getZone().isActive() && s.getZone().getWarehouse().isActive())
                .orElseThrow(() -> ResourceNotFoundException.of("Shelf", shelfId));
        if (tierLevel < 0 || tierLevel >= shelf.getMaxTiers()) {
            throw ResourceNotFoundException.of("ShelfTier", shelf.getCode() + "#" + tierLevel);
        }
        if (shelf.getZone().getZoneType() != product.getRequiredZoneType()) {
            throw new ZoneMismatchException(
                    product.getSku(),
                    product.getRequiredZoneType(),
                    shelf.getCode(),
                    shelf.getZone().getZoneType()
            );
        }
        return shelf;
    }

    private LotEntity resolveLot(TaskLineRequest lineReq, ProductEntity product) {
        if (lineReq.lotId() != null) {
            LotEntity lot = lotRepository.findById(lineReq.lotId())
                    .orElseThrow(() -> ResourceNotFoundException.of("Lot", lineReq.lotId()));
            if (!lot.getProduct().getId().equals(product.getId())) {
                throw new IllegalArgumentException(
                        "A megadott sarzs (" + lot.getLotNumber() + ") nem a kiválasztott termékhez tartozik."
                );
            }
            return lot;
        }
        if (lineReq.inventoryId() != null) {
            LotEntity lot = inventoryItemRepository.findById(lineReq.inventoryId())
                    .orElseThrow(() -> ResourceNotFoundException.of("InventoryItem", lineReq.inventoryId()))
                    .getLot();
            if (!lot.getProduct().getId().equals(product.getId())) {
                throw new IllegalArgumentException(
                        "A megadott készlettétel (#" + lineReq.inventoryId() + ") nem a kiválasztott termékhez tartozik."
                );
            }
            return lot;
        }
        return lotRepository.findByProductId(product.getId()).stream()
                .findFirst()
                .orElseThrow(() -> ResourceNotFoundException.of("Lot", product.getSku()));
    }

    private int defaultTier(Integer tierLevel) {
        return tierLevel != null ? tierLevel : ValidationConstants.DEFAULT_TIER_LEVEL;
    }

    protected TaskEntity getTaskOrThrow(Long id) {
        Objects.requireNonNull(id, "id must not be null");
        return taskRepository.findByIdWithDetails(id)
                .orElseThrow(() -> ResourceNotFoundException.of(RESOURCE_TYPE, id));
    }

    TaskResponse toResponse(TaskEntity task) {
        return toResponse(task, task.getLines(), loadTaskUsernames(List.of(task)));
    }

    private TaskResponse toResponse(TaskEntity task, List<TaskLineEntity> lines, Map<Long, String> usernames) {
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

    private Map<Long, List<TaskLineEntity>> loadLinesByTaskId(List<TaskEntity> tasks) {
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

    private Map<Long, String> loadTaskUsernames(List<TaskEntity> tasks) {
        List<Long> userIds = new ArrayList<>(tasks.size() * 2);
        for (TaskEntity task : tasks) {
            userIds.add(task.getCreatedBy());
            userIds.add(task.getAssignedTo());
        }
        return auditService.loadUsernames(userIds);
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

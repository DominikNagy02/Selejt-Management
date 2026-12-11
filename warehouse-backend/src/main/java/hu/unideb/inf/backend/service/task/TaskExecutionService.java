package hu.unideb.inf.backend.service.task;

import hu.unideb.inf.backend.model.entity.DeliveryOrderEntity;
import hu.unideb.inf.backend.model.entity.DeliveryOrderLineEntity;
import hu.unideb.inf.backend.model.entity.InventoryItemEntity;
import hu.unideb.inf.backend.model.entity.LotEntity;
import hu.unideb.inf.backend.model.entity.ShelfEntity;
import hu.unideb.inf.backend.model.entity.StockReservationEntity;
import hu.unideb.inf.backend.model.entity.TaskEntity;
import hu.unideb.inf.backend.model.entity.TaskLineEntity;
import hu.unideb.inf.backend.repository.DeliveryOrderRepository;
import hu.unideb.inf.backend.repository.InventoryItemRepository;
import hu.unideb.inf.backend.repository.StockReservationRepository;
import hu.unideb.inf.backend.repository.TaskLineRepository;
import hu.unideb.inf.backend.repository.TaskRepository;
import hu.unideb.inf.backend.service.audit.AuditService;
import hu.unideb.inf.backend.service.audit.StockMovementCommand;
import hu.unideb.inf.backend.service.inventory.InventoryService;
import hu.unideb.inf.backend.service.reservation.StockReservationService;
import hu.unideb.inf.core.dto.InboundRequest;
import hu.unideb.inf.core.dto.InboundResponse;
import hu.unideb.inf.core.dto.ScrapRequest;
import hu.unideb.inf.core.dto.TaskCompleteRequest;
import hu.unideb.inf.core.dto.TaskResponse;
import hu.unideb.inf.core.dto.TransferRequest;
import hu.unideb.inf.core.enums.DeliveryOrderStatus;
import hu.unideb.inf.core.enums.ReservationStatus;
import hu.unideb.inf.core.enums.ReservationType;
import hu.unideb.inf.core.enums.Role;
import hu.unideb.inf.core.enums.TaskStatus;
import hu.unideb.inf.core.enums.TaskType;
import hu.unideb.inf.core.exception.ForbiddenOperationException;
import hu.unideb.inf.core.exception.ReservationConflictException;
import hu.unideb.inf.core.exception.ResourceNotFoundException;
import hu.unideb.inf.shared.schemas.ValidationConstants;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

@Service
@Transactional
public class TaskExecutionService {

    private final TaskRepository taskRepository;
    private final TaskLineRepository taskLineRepository;
    private final DeliveryOrderRepository deliveryOrderRepository;
    private final InventoryItemRepository inventoryItemRepository;
    private final StockReservationRepository stockReservationRepository;
    private final StockReservationService stockReservationService;
    private final TaskStateMachine taskStateMachine;
    private final InventoryService inventoryService;
    private final AuditService auditService;
    private final TaskQueryService taskQueryService;
    private final Clock clock;

    public TaskExecutionService(
            TaskRepository taskRepository,
            TaskLineRepository taskLineRepository,
            DeliveryOrderRepository deliveryOrderRepository,
            InventoryItemRepository inventoryItemRepository,
            StockReservationRepository stockReservationRepository,
            StockReservationService stockReservationService,
            TaskStateMachine taskStateMachine,
            InventoryService inventoryService,
            AuditService auditService,
            TaskQueryService taskQueryService,
            Clock clock
    ) {
        this.taskRepository = Objects.requireNonNull(taskRepository, "taskRepository must not be null");
        this.taskLineRepository = Objects.requireNonNull(taskLineRepository, "taskLineRepository must not be null");
        this.deliveryOrderRepository = Objects.requireNonNull(
                deliveryOrderRepository,
                "deliveryOrderRepository must not be null"
        );
        this.inventoryItemRepository = Objects.requireNonNull(
                inventoryItemRepository,
                "inventoryItemRepository must not be null"
        );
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
        this.auditService = Objects.requireNonNull(auditService, "auditService must not be null");
        this.taskQueryService = Objects.requireNonNull(taskQueryService, "taskQueryService must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    public TaskResponse accept(Long taskId, Long workerId) {
        Objects.requireNonNull(workerId, "workerId must not be null");
        TaskEntity task = taskQueryService.getTaskOrThrow(taskId);
        taskStateMachine.transition(taskId, task.getStatus(), TaskStatus.IN_PROGRESS);
        if (task.getAssignedTo() != null && !task.getAssignedTo().equals(workerId)) {
            throw new ForbiddenOperationException("A feladat már másik raktároshoz van hozzárendelve.");
        }

        task.setAssignedTo(workerId);
        task.setStatus(TaskStatus.IN_PROGRESS);
        task.setStartedAt(Instant.now(clock));
        TaskEntity saved = taskRepository.saveAndFlush(task);
        auditService.recordEvent("TASK", saved.getId(), "ACCEPT", "assignedTo=" + workerId, workerId);
        return taskQueryService.toResponse(saved);
    }

    public TaskResponse complete(Long taskId, TaskCompleteRequest request, Long actorId, Role actorRole) {
        Objects.requireNonNull(request, "request must not be null");
        Objects.requireNonNull(actorId, "actorId must not be null");
        TaskEntity task = taskQueryService.getTaskOrThrow(taskId);
        if (actorRole == Role.WORKER && !Objects.equals(task.getAssignedTo(), actorId)) {
            throw new ForbiddenOperationException("Csak a feladathoz kijelölt raktáros zárhatja le a feladatot.");
        }

        taskStateMachine.transition(taskId, task.getStatus(), TaskStatus.COMPLETED);
        verifyExpectedQuantity(task, request.completedQuantity());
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

        updateDeliveryOrderStatusAfterPicking(task.getDeliveryOrder());

        task.setStatus(TaskStatus.COMPLETED);
        task.setCompletedAt(Instant.now(clock));
        if (request.note() != null && !request.note().isBlank()) {
            task.setNote(request.note().trim());
        }
        TaskEntity saved = taskRepository.saveAndFlush(task);
        auditService.recordEvent(
                "TASK",
                saved.getId(),
                "COMPLETE",
                "type=" + saved.getTaskType() + ", shelf=" + request.scannedShelfCode().trim(),
                actorId
        );
        return taskQueryService.toResponse(saved);
    }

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
        TaskEntity task = taskQueryService.getTaskOrThrow(taskId);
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
        auditService.recordEvent("TASK", saved.getId(), "CANCEL", saved.getCancelReason(), actorId);
        return taskQueryService.toResponse(saved);
    }

    private void verifyExpectedQuantity(TaskEntity task, int completedQuantity) {
        int expectedTotalQuantity = task.getLines().stream()
                .mapToInt(TaskLineEntity::getQuantity)
                .sum();
        if (completedQuantity != expectedTotalQuantity) {
            throw new IllegalArgumentException(
                    "A teljesített mennyiség (" + completedQuantity
                            + " db) nem egyezik a feladat elvárt mennyiségével ("
                            + expectedTotalQuantity + " db)."
            );
        }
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

    private void updateDeliveryOrderStatusAfterPicking(DeliveryOrderEntity order) {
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

    private int defaultTier(Integer tierLevel) {
        return tierLevel != null ? tierLevel : ValidationConstants.DEFAULT_TIER_LEVEL;
    }
}

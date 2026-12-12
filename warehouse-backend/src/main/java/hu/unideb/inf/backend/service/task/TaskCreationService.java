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
import hu.unideb.inf.backend.service.capacity.CapacityValidator;
import hu.unideb.inf.backend.service.reservation.ReservationCommand;
import hu.unideb.inf.backend.service.reservation.StockReservationService;
import hu.unideb.inf.core.dto.TaskCreateRequest;
import hu.unideb.inf.core.dto.TaskLineRequest;
import hu.unideb.inf.core.dto.TaskResponse;
import hu.unideb.inf.core.enums.DeliveryOrderStatus;
import hu.unideb.inf.core.enums.ReservationStatus;
import hu.unideb.inf.core.enums.ReservationType;
import hu.unideb.inf.core.enums.TaskStatus;
import hu.unideb.inf.core.enums.TaskType;
import hu.unideb.inf.core.exception.InvalidTransferException;
import hu.unideb.inf.core.exception.ReservationConflictException;
import hu.unideb.inf.core.exception.ResourceNotFoundException;
import hu.unideb.inf.core.exception.ZoneMismatchException;
import hu.unideb.inf.shared.schemas.ValidationConstants;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

@Service
@Transactional
public class TaskCreationService {

    private final TaskRepository taskRepository;
    private final TaskLineRepository taskLineRepository;
    private final DeliveryOrderRepository deliveryOrderRepository;
    private final ProductRepository productRepository;
    private final InventoryItemRepository inventoryItemRepository;
    private final LotRepository lotRepository;
    private final ShelfRepository shelfRepository;
    private final StockReservationRepository stockReservationRepository;
    private final StockReservationService stockReservationService;
    private final CapacityValidator capacityValidator;
    private final AuditService auditService;
    private final TaskQueryService taskQueryService;
    private final Clock clock;

    public TaskCreationService(
            TaskRepository taskRepository,
            TaskLineRepository taskLineRepository,
            DeliveryOrderRepository deliveryOrderRepository,
            ProductRepository productRepository,
            InventoryItemRepository inventoryItemRepository,
            LotRepository lotRepository,
            ShelfRepository shelfRepository,
            StockReservationRepository stockReservationRepository,
            StockReservationService stockReservationService,
            CapacityValidator capacityValidator,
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
        this.capacityValidator = Objects.requireNonNull(capacityValidator, "capacityValidator must not be null");
        this.auditService = Objects.requireNonNull(auditService, "auditService must not be null");
        this.taskQueryService = Objects.requireNonNull(taskQueryService, "taskQueryService must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    public TaskResponse create(TaskCreateRequest request, Long actorId) {
        Objects.requireNonNull(request, "request must not be null");
        Objects.requireNonNull(actorId, "actorId must not be null");

        boolean hasLines = request.lines() != null && !request.lines().isEmpty();
        ProductEntity topLevelProduct = resolveTopLevelProduct(request, hasLines);
        validateTopLevelQuantity(request, hasLines);

        int priority = request.priority() != null ? request.priority() : ValidationConstants.DEFAULT_PRIORITY;
        DeliveryOrderEntity deliveryOrder = resolveDeliveryOrder(request);

        TaskEntity task = new TaskEntity(
                request.taskType(),
                TaskStatus.PENDING,
                priority,
                deliveryOrder,
                actorId,
                request.assignedToId(),
                request.note()
        );
        task.setCreatedAt(Instant.now(clock));
        task = taskRepository.saveAndFlush(task);

        switch (request.taskType()) {
            case PICKING -> createPickingLines(task, topLevelProduct, deliveryOrder, request, hasLines, actorId);
            case TRANSFER -> createTransferLines(task, topLevelProduct, request, actorId);
            case PUTAWAY -> createPutawayLines(task, topLevelProduct, request);
            case SCRAP -> createScrapLines(task, topLevelProduct, request);
        }

        TaskEntity saved = taskRepository.saveAndFlush(task);
        auditService.recordEvent(
                "TASK",
                saved.getId(),
                "CREATE",
                "type=" + saved.getTaskType() + ", priority=" + saved.getPriority(),
                actorId
        );
        return taskQueryService.toResponse(saved);
    }

    private ProductEntity resolveTopLevelProduct(TaskCreateRequest request, boolean hasLines) {
        if (request.productId() == null) {
            if (!hasLines) {
                throw new IllegalArgumentException(
                        "Tételsorok (lines) hiányában a termék azonosítója (productId) kötelező."
                );
            }
            return null;
        }
        return productRepository.findById(request.productId())
                .filter(ProductEntity::isActive)
                .orElseThrow(() -> ResourceNotFoundException.of("Product", request.productId()));
    }

    private void validateTopLevelQuantity(TaskCreateRequest request, boolean hasLines) {
        if (!hasLines) {
            if (request.quantity() == null || request.quantity() <= 0) {
                throw new IllegalArgumentException(
                        "Tételsorok (lines) hiányában a pozitív mennyiség (quantity) kötelező."
                );
            }
            return;
        }
        int lineSum = 0;
        for (TaskLineRequest line : request.lines()) {
            if (line.quantity() <= 0) {
                throw new IllegalArgumentException("A feladat tétel mennyiségének pozitívnak kell lennie.");
            }
            lineSum += line.quantity();
        }
        if (request.quantity() != null && request.quantity() != lineSum) {
            throw new IllegalArgumentException(
                    "A megadott mennyiség (" + request.quantity()
                            + ") nem egyezik a tételsorok összegével (" + lineSum + ")."
            );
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
            ProductEntity topLevelProduct,
            DeliveryOrderEntity deliveryOrder,
            TaskCreateRequest request,
            boolean hasLines,
            Long actorId
    ) {
        if (!hasLines) {
            appendPickingLinesForProduct(task, topLevelProduct, deliveryOrder, request.quantity(), null, actorId, 1);
            return;
        }

        int lineNo = 1;
        for (TaskLineRequest lineReq : request.lines()) {
            if (lineReq.inventoryId() != null) {
                InventoryItemEntity sourceItem = findInventoryItemOrThrow(lineReq.inventoryId());
                ProductEntity lineProduct = resolveAndCheckLineProduct(
                        sourceItem.getLot().getProduct(),
                        topLevelProduct
                );
                DeliveryOrderLineEntity doLine = resolveMatchingDeliveryOrderLine(
                        deliveryOrder,
                        lineProduct,
                        sourceItem.getLot().getId(),
                        lineReq.quantity()
                );
                markDeliveryOrderInPicking(deliveryOrder);
                TaskLineEntity savedLine = taskLineRepository.saveAndFlush(new TaskLineEntity(
                        task,
                        lineNo++,
                        sourceItem.getLot(),
                        sourceItem,
                        sourceItem.getShelf(),
                        sourceItem.getTierLevel(),
                        null,
                        null,
                        doLine,
                        lineReq.quantity(),
                        0
                ));
                task.getLines().add(savedLine);
                stockReservationService.reserveItem(
                        sourceItem,
                        lineReq.quantity(),
                        ReservationType.PICKING,
                        actorId,
                        savedLine,
                        doLine
                );
            } else if (lineReq.lotId() != null) {
                LotEntity lot = findLotOrThrow(lineReq.lotId());
                ProductEntity lineProduct = resolveAndCheckLineProduct(lot.getProduct(), topLevelProduct);
                lineNo = appendPickingLinesForProduct(
                        task,
                        lineProduct,
                        deliveryOrder,
                        lineReq.quantity(),
                        lot.getId(),
                        actorId,
                        lineNo
                );
            } else {
                if (topLevelProduct == null) {
                    throw new IllegalArgumentException(
                            "Többtermékes kigyűjtési tételhez az inventoryId vagy lotId megadása kötelező."
                    );
                }
                lineNo = appendPickingLinesForProduct(
                        task,
                        topLevelProduct,
                        deliveryOrder,
                        lineReq.quantity(),
                        null,
                        actorId,
                        lineNo
                );
            }
        }
    }

    private int appendPickingLinesForProduct(
            TaskEntity task,
            ProductEntity product,
            DeliveryOrderEntity deliveryOrder,
            int quantity,
            Long explicitLotId,
            Long actorId,
            int startLineNo
    ) {
        DeliveryOrderLineEntity doLine = resolveMatchingDeliveryOrderLine(
                deliveryOrder,
                product,
                explicitLotId,
                quantity
        );
        markDeliveryOrderInPicking(deliveryOrder);

        Long requestedLotId = explicitLotId != null
                ? explicitLotId
                : (doLine.getRequestedLot() != null ? doLine.getRequestedLot().getId() : null);
        List<StockReservationEntity> reservations = stockReservationService.reserve(
                ReservationCommand.forPicking(
                        product.getId(),
                        quantity,
                        actorId,
                        null,
                        null,
                        doLine,
                        requestedLotId
                )
        );

        int lineNo = startLineNo;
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
        return lineNo;
    }

    private DeliveryOrderLineEntity resolveMatchingDeliveryOrderLine(
            DeliveryOrderEntity deliveryOrder,
            ProductEntity product,
            Long specificLotId,
            int quantity
    ) {
        List<DeliveryOrderLineEntity> matchingLines = deliveryOrder.getLines().stream()
                .filter(line -> line.getProduct().getId().equals(product.getId()))
                .filter(line -> specificLotId == null
                        || line.getRequestedLot() == null
                        || line.getRequestedLot().getId().equals(specificLotId))
                .toList();
        if (matchingLines.isEmpty()) {
            throw new IllegalArgumentException(
                    "A megadott termék (" + product.getSku()
                            + ") nem szerepel a kiszállítási megbízás tételei között."
            );
        }

        int maxRemaining = 0;
        for (DeliveryOrderLineEntity candidate : matchingLines) {
            int activeReserved = stockReservationRepository.findByDeliveryOrderLineId(candidate.getId()).stream()
                    .filter(res -> res.getStatus() == ReservationStatus.ACTIVE)
                    .mapToInt(StockReservationEntity::getQuantity)
                    .sum();
            int remaining = Math.max(0, candidate.getQuantity() - candidate.getPickedQuantity() - activeReserved);
            maxRemaining = Math.max(maxRemaining, remaining);
            if (remaining >= quantity) {
                return candidate;
            }
        }
        throw new IllegalArgumentException(
                "A kigyűjtendő mennyiség (" + quantity
                        + ") meghaladja a kiszállítási megbízás még ki nem adott mennyiségét ("
                        + maxRemaining + ")."
        );
    }

    private void markDeliveryOrderInPicking(DeliveryOrderEntity deliveryOrder) {
        if (deliveryOrder.getStatus() == DeliveryOrderStatus.OPEN) {
            deliveryOrder.setStatus(DeliveryOrderStatus.IN_PICKING);
            deliveryOrderRepository.saveAndFlush(deliveryOrder);
        }
    }

    private void createTransferLines(
            TaskEntity task,
            ProductEntity topLevelProduct,
            TaskCreateRequest request,
            Long actorId
    ) {
        List<TaskLineRequest> requestedLines = resolveLineRequests(request);
        int lineNo = 1;
        for (TaskLineRequest lineReq : requestedLines) {
            int targetTier = defaultTier(lineReq.toTierLevel());
            if (lineReq.inventoryId() != null) {
                InventoryItemEntity sourceItem = findInventoryItemOrThrow(lineReq.inventoryId());
                ProductEntity lineProduct = resolveAndCheckLineProduct(
                        sourceItem.getLot().getProduct(),
                        topLevelProduct
                );
                ShelfEntity targetShelf = resolveActiveShelfAndTier(lineReq.toShelfId(), targetTier, lineProduct);
                validateTransferDestination(sourceItem, targetShelf, targetTier, lineProduct, lineReq.quantity());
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
                reserveForTransferLine(sourceItem, lineReq.quantity(), actorId, savedLine);
            } else {
                ProductEntity lineProduct;
                Long lotId = null;
                if (lineReq.lotId() != null) {
                    LotEntity lot = findLotOrThrow(lineReq.lotId());
                    lineProduct = resolveAndCheckLineProduct(lot.getProduct(), topLevelProduct);
                    lotId = lot.getId();
                } else if (topLevelProduct != null) {
                    lineProduct = topLevelProduct;
                } else {
                    throw new IllegalArgumentException(
                            "Többtermékes áthelyezési tételhez az inventoryId vagy lotId megadása kötelező."
                    );
                }

                ShelfEntity targetShelf = resolveActiveShelfAndTier(lineReq.toShelfId(), targetTier, lineProduct);
                List<StockReservationEntity> reservations = stockReservationService.reserve(
                        new ReservationCommand(
                                lineProduct.getId(),
                                lineReq.quantity(),
                                ReservationType.TRANSFER,
                                actorId,
                                null,
                                null,
                                null,
                                lotId
                        )
                );
                for (StockReservationEntity reservation : reservations) {
                    InventoryItemEntity sourceItem = reservation.getInventoryItem();
                    validateTransferDestination(
                            sourceItem,
                            targetShelf,
                            targetTier,
                            lineProduct,
                            reservation.getQuantity()
                    );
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
            Long actorId,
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
                    TaskQueryService.OPEN_TASK_STATUSES,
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
                        actorId,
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
                actorId,
                savedLine,
                null
        );
    }

    private void createPutawayLines(TaskEntity task, ProductEntity topLevelProduct, TaskCreateRequest request) {
        List<TaskLineRequest> requestedLines = resolveLineRequests(request);
        int lineNo = 1;
        for (TaskLineRequest lineReq : requestedLines) {
            LotEntity lot = resolveLotForPutaway(lineReq, topLevelProduct);
            ProductEntity lineProduct = lot.getProduct();
            int targetTier = defaultTier(lineReq.toTierLevel());
            ShelfEntity targetShelf = resolveActiveShelfAndTier(lineReq.toShelfId(), targetTier, lineProduct);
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

    private void createScrapLines(TaskEntity task, ProductEntity topLevelProduct, TaskCreateRequest request) {
        List<TaskLineRequest> requestedLines = resolveLineRequests(request);
        int lineNo = 1;
        for (TaskLineRequest lineReq : requestedLines) {
            if (lineReq.inventoryId() == null) {
                throw new IllegalArgumentException("Selejtezési feladathoz az inventoryId megadása kötelező.");
            }
            InventoryItemEntity sourceItem = findInventoryItemOrThrow(lineReq.inventoryId());
            resolveAndCheckLineProduct(sourceItem.getLot().getProduct(), topLevelProduct);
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

    private ProductEntity resolveAndCheckLineProduct(ProductEntity lineProduct, ProductEntity topLevelProduct) {
        if (!lineProduct.isActive()) {
            throw ResourceNotFoundException.of("Product", lineProduct.getId());
        }
        if (topLevelProduct != null && !lineProduct.getId().equals(topLevelProduct.getId())) {
            throw new IllegalArgumentException(
                    "A megadott tétel terméke (" + lineProduct.getSku()
                            + ") nem egyezik a kiválasztott termékkel (" + topLevelProduct.getSku() + ")."
            );
        }
        return lineProduct;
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

    private LotEntity resolveLotForPutaway(TaskLineRequest lineReq, ProductEntity topLevelProduct) {
        if (lineReq.lotId() != null) {
            LotEntity lot = findLotOrThrow(lineReq.lotId());
            resolveAndCheckLineProduct(lot.getProduct(), topLevelProduct);
            return lot;
        }
        if (lineReq.inventoryId() != null) {
            LotEntity lot = findInventoryItemOrThrow(lineReq.inventoryId()).getLot();
            resolveAndCheckLineProduct(lot.getProduct(), topLevelProduct);
            return lot;
        }
        if (topLevelProduct == null) {
            throw new IllegalArgumentException(
                    "Többtermékes betárolási tételhez a lotId vagy inventoryId megadása kötelező."
            );
        }
        return lotRepository.findByProductId(topLevelProduct.getId()).stream()
                .findFirst()
                .orElseThrow(() -> ResourceNotFoundException.of("Lot", topLevelProduct.getSku()));
    }

    private InventoryItemEntity findInventoryItemOrThrow(Long inventoryId) {
        return inventoryItemRepository.findById(inventoryId)
                .orElseThrow(() -> ResourceNotFoundException.of("InventoryItem", inventoryId));
    }

    private LotEntity findLotOrThrow(Long lotId) {
        return lotRepository.findById(lotId)
                .orElseThrow(() -> ResourceNotFoundException.of("Lot", lotId));
    }

    private int defaultTier(Integer tierLevel) {
        return tierLevel != null ? tierLevel : ValidationConstants.DEFAULT_TIER_LEVEL;
    }
}

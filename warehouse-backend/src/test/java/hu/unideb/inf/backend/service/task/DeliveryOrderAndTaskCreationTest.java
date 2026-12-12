package hu.unideb.inf.backend.service.task;

import hu.unideb.inf.backend.model.entity.ProductEntity;
import hu.unideb.inf.backend.model.entity.ShelfEntity;
import hu.unideb.inf.backend.model.entity.WarehouseEntity;
import hu.unideb.inf.backend.model.entity.ZoneEntity;
import hu.unideb.inf.backend.repository.AuditEventRepository;
import hu.unideb.inf.backend.repository.DeliveryOrderLineRepository;
import hu.unideb.inf.backend.repository.DeliveryOrderRepository;
import hu.unideb.inf.backend.repository.InventoryItemRepository;
import hu.unideb.inf.backend.repository.LotRepository;
import hu.unideb.inf.backend.repository.ProductRepository;
import hu.unideb.inf.backend.repository.ShelfRepository;
import hu.unideb.inf.backend.repository.StockMovementRepository;
import hu.unideb.inf.backend.repository.StockReservationRepository;
import hu.unideb.inf.backend.repository.TaskLineRepository;
import hu.unideb.inf.backend.repository.TaskRepository;
import hu.unideb.inf.backend.repository.WarehouseRepository;
import hu.unideb.inf.backend.repository.ZoneRepository;
import hu.unideb.inf.backend.service.inventory.InventoryService;
import hu.unideb.inf.backend.service.reservation.StockReservationService;
import hu.unideb.inf.core.dto.DeliveryOrderCreateRequest;
import hu.unideb.inf.core.dto.DeliveryOrderItemRequest;
import hu.unideb.inf.core.dto.DeliveryOrderResponse;
import hu.unideb.inf.core.dto.InboundRequest;
import hu.unideb.inf.core.dto.InboundResponse;
import hu.unideb.inf.core.dto.PageResponse;
import hu.unideb.inf.core.dto.TaskCompleteRequest;
import hu.unideb.inf.core.dto.TaskCreateRequest;
import hu.unideb.inf.core.dto.TaskLineRequest;
import hu.unideb.inf.core.dto.TaskResponse;
import hu.unideb.inf.core.enums.DeliveryOrderStatus;
import hu.unideb.inf.core.enums.MovementType;
import hu.unideb.inf.core.enums.ReservationStatus;
import hu.unideb.inf.core.enums.Role;
import hu.unideb.inf.core.enums.StorageType;
import hu.unideb.inf.core.enums.TaskStatus;
import hu.unideb.inf.core.enums.TaskType;
import hu.unideb.inf.core.enums.ZoneType;
import hu.unideb.inf.core.exception.DuplicateResourceException;
import hu.unideb.inf.core.exception.ForbiddenOperationException;
import hu.unideb.inf.core.exception.InsufficientStockException;
import hu.unideb.inf.core.exception.InvalidTaskStateException;
import hu.unideb.inf.core.exception.InvalidTransferException;
import hu.unideb.inf.core.exception.ReservationConflictException;
import hu.unideb.inf.core.exception.ResourceNotFoundException;
import hu.unideb.inf.core.exception.ShelfCapacityExceededException;
import hu.unideb.inf.core.exception.ZoneMismatchException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

@SpringBootTest(properties = "wms.scheduling.enabled=false")
@ActiveProfiles("test")
class DeliveryOrderAndTaskCreationTest {

    @Autowired
    private DeliveryOrderService deliveryOrderService;

    @Autowired
    private TaskService taskService;

    @Autowired
    private InventoryService inventoryService;

    @Autowired
    private StockReservationService stockReservationService;

    @Autowired
    private StockReservationRepository stockReservationRepository;

    @Autowired
    private StockMovementRepository stockMovementRepository;

    @Autowired
    private AuditEventRepository auditEventRepository;

    @Autowired
    private TaskLineRepository taskLineRepository;

    @Autowired
    private TaskRepository taskRepository;

    @Autowired
    private DeliveryOrderLineRepository deliveryOrderLineRepository;

    @Autowired
    private DeliveryOrderRepository deliveryOrderRepository;

    @Autowired
    private InventoryItemRepository inventoryItemRepository;

    @Autowired
    private LotRepository lotRepository;

    @Autowired
    private ShelfRepository shelfRepository;

    @Autowired
    private ZoneRepository zoneRepository;

    @Autowired
    private WarehouseRepository warehouseRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long dispatcherId;
    private Long workerId;
    private ShelfEntity sourceShelf;
    private ShelfEntity targetShelf;
    private ShelfEntity chilledShelf;
    private ProductEntity product;

    @BeforeEach
    void setUp() {
        cleanUp();
        jdbcTemplate.update(
                "INSERT INTO users (username, password_hash, full_name, role, active, version, created_at, updated_at) "
                        + "VALUES ('f9_disp', 'hash', 'Dispatcher', 'DISPATCHER', true, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)"
        );
        jdbcTemplate.update(
                "INSERT INTO users (username, password_hash, full_name, role, active, version, created_at, updated_at) "
                        + "VALUES ('f9_worker', 'hash', 'Worker', 'WORKER', true, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)"
        );
        dispatcherId = jdbcTemplate.queryForObject("SELECT id FROM users WHERE username = 'f9_disp'", Long.class);
        workerId = jdbcTemplate.queryForObject("SELECT id FROM users WHERE username = 'f9_worker'", Long.class);

        WarehouseEntity wh = warehouseRepository.save(new WarehouseEntity("WH-F9-01", "Debrecen", "Cím", true));
        ZoneEntity normalZone = zoneRepository.save(new ZoneEntity(wh, "Z-F9-N", "Normál", ZoneType.NORMAL, true));
        ZoneEntity chilledZone = zoneRepository.save(new ZoneEntity(wh, "Z-F9-C", "Hűtött", ZoneType.CHILLED, true));
        sourceShelf = shelfRepository.save(new ShelfEntity(
                normalZone, "S-F9-01", StorageType.RACK, 3,
                new BigDecimal("200.000"), new BigDecimal("4.000000"), true
        ));
        targetShelf = shelfRepository.save(new ShelfEntity(
                normalZone, "S-F9-02", StorageType.RACK, 3,
                new BigDecimal("200.000"), new BigDecimal("4.000000"), true
        ));
        chilledShelf = shelfRepository.save(new ShelfEntity(
                chilledZone, "S-F9-03", StorageType.RACK, 2,
                new BigDecimal("200.000"), new BigDecimal("4.000000"), true
        ));
        product = productRepository.save(new ProductEntity(
                "SKU-F9-01", "5994000000001", "Kapcsoló", null,
                new BigDecimal("1.000"), new BigDecimal("0.010000"), ZoneType.NORMAL, 5, true
        ));
    }

    @AfterEach
    void tearDown() {
        cleanUp();
    }

    private void cleanUp() {
        jdbcTemplate.update("DELETE FROM stock_movements");
        jdbcTemplate.update("DELETE FROM audit_events");
        stockReservationRepository.deleteAll();
        taskLineRepository.deleteAll();
        taskRepository.deleteAll();
        deliveryOrderLineRepository.deleteAll();
        deliveryOrderRepository.deleteAll();
        inventoryItemRepository.deleteAll();
        lotRepository.deleteAll();
        shelfRepository.deleteAll();
        zoneRepository.deleteAll();
        warehouseRepository.deleteAll();
        productRepository.deleteAll();
        jdbcTemplate.update("DELETE FROM users WHERE username IN ('f9_disp', 'f9_worker')");
    }

    @Test
    void createsDeliveryOrderAndPickingTransferPutawayAndScrapTasks() {
        InboundResponse stock = inventoryService.receive(new InboundRequest(
                product.getId(), sourceShelf.getId(), 0, "BATCH-F9-1", LocalDate.of(2027, 12, 31), 20
        ), workerId);
        Long lotId = lotRepository.findByProductIdAndLotNumber(product.getId(), "BATCH-F9-1").orElseThrow().getId();

        DeliveryOrderResponse order = deliveryOrderService.create(new DeliveryOrderCreateRequest(
                "DO-2026-001",
                "Alfa Kft.",
                LocalDate.of(2026, 12, 20),
                List.of(new DeliveryOrderItemRequest(product.getId(), lotId, 5))
        ), dispatcherId);
        assertNotNull(order.id());
        assertEquals(DeliveryOrderStatus.OPEN, order.status());
        assertEquals(1, order.items().size());
        assertEquals(order.id(), deliveryOrderService.findById(order.id()).id());
        assertEquals(1, deliveryOrderService.findAll(null, null, PageRequest.of(0, 10)).totalElements());
        assertEquals(1, deliveryOrderService.findAll(DeliveryOrderStatus.OPEN, "alfa", Pageable.unpaged()).content().size());
        assertEquals(1, deliveryOrderService.findAll(null, "Alfa", PageRequest.of(0, 10)).content().size());

        assertThrows(DuplicateResourceException.class, () -> deliveryOrderService.create(new DeliveryOrderCreateRequest(
                "DO-2026-001", "Másik", null, List.of(new DeliveryOrderItemRequest(product.getId(), null, 1))
        ), dispatcherId));
        assertThrows(ResourceNotFoundException.class, () -> deliveryOrderService.findById(99999L));

        // PICKING task linked to DO -> creates reservation and transitions DO to IN_PICKING
        TaskResponse pickingTask = taskService.create(new TaskCreateRequest(
                TaskType.PICKING, 1, product.getId(), null, null, null, null, null,
                5, order.id(), workerId, "Sürgős kigyűjtés", null
        ), dispatcherId);
        assertEquals(TaskStatus.PENDING, pickingTask.status());
        assertEquals(1, pickingTask.priority());
        assertEquals(5, pickingTask.quantity());
        assertEquals(1, pickingTask.lines().size());
        assertEquals(DeliveryOrderStatus.IN_PICKING, deliveryOrderService.findById(order.id()).status());

        // TRANSFER task with explicit inventoryId
        TaskResponse transferExplicit = taskService.create(new TaskCreateRequest(
                TaskType.TRANSFER, 2, product.getId(), stock.inventoryItemId(),
                sourceShelf.getId(), 0, targetShelf.getId(), 1, 4, null, workerId, "Áthelyezés", null
        ), dispatcherId);
        assertEquals(TaskType.TRANSFER, transferExplicit.taskType());
        assertEquals("S-F9-02", transferExplicit.toShelfCode());
        assertEquals(1, transferExplicit.toTierLevel());

        // TRANSFER task without inventoryId (auto FIFO/FEFO allocation)
        TaskResponse transferAuto = taskService.create(new TaskCreateRequest(
                TaskType.TRANSFER, null, product.getId(), null,
                null, null, targetShelf.getId(), 2, 3, null, workerId, null, null
        ), dispatcherId);
        assertEquals(3, transferAuto.priority());
        assertEquals(3, transferAuto.quantity());

        // PUTAWAY task with explicit line
        TaskResponse putawayTask = taskService.create(new TaskCreateRequest(
                TaskType.PUTAWAY, 4, product.getId(), null, null, null, targetShelf.getId(), 0, 2, null, null, "Betárolás",
                List.of(new TaskLineRequest(null, lotId, null, null, targetShelf.getId(), 0, 2))
        ), dispatcherId);
        assertEquals(TaskType.PUTAWAY, putawayTask.taskType());
        assertEquals("S-F9-02", putawayTask.toShelfCode());

        // SCRAP task
        TaskResponse scrapTask = taskService.create(new TaskCreateRequest(
                TaskType.SCRAP, 5, product.getId(), stock.inventoryItemId(),
                sourceShelf.getId(), 0, null, null, 2, null, null, "Selejt", null
        ), dispatcherId);
        assertEquals(TaskType.SCRAP, scrapTask.taskType());

        // Queries & priority order for my-tasks
        assertEquals(5, taskService.findAll(null, null, null, null, PageRequest.of(0, 10)).totalElements());
        assertEquals(1, taskService.findAll(TaskStatus.PENDING, TaskType.PICKING, order.id(), workerId, PageRequest.of(0, 10)).content().size());
        PageResponse<TaskResponse> myTasks = taskService.findMyTasks(workerId, null, PageRequest.of(0, 10));
        assertEquals(3, myTasks.totalElements());
        assertEquals(1, myTasks.content().get(0).priority());
        assertEquals(2, myTasks.content().get(1).priority());
        assertEquals(3, myTasks.content().get(2).priority());
        assertEquals(3, taskService.findMyTasks(workerId, TaskStatus.PENDING, PageRequest.of(0, 10)).totalElements());
        assertEquals(pickingTask.id(), taskService.findById(pickingTask.id()).id());

        // Validation guards
        assertThrows(IllegalArgumentException.class, () -> taskService.create(new TaskCreateRequest(
                TaskType.PICKING, 1, product.getId(), null, null, null, null, null, 1, null, null, null, null
        ), dispatcherId));
        assertThrows(IllegalArgumentException.class, () -> taskService.create(new TaskCreateRequest(
                TaskType.TRANSFER, 2, product.getId(), stock.inventoryItemId(), null, null, null, null, 1, null, null, null, null
        ), dispatcherId));
        assertThrows(IllegalArgumentException.class, () -> taskService.create(new TaskCreateRequest(
                TaskType.SCRAP, 2, product.getId(), null, null, null, null, null, 1, null, null, null, null
        ), dispatcherId));
        assertThrows(ZoneMismatchException.class, () -> taskService.create(new TaskCreateRequest(
                TaskType.PUTAWAY, 3, product.getId(), stock.inventoryItemId(), null, null, chilledShelf.getId(), 0, 1, null, null, null, null
        ), dispatcherId));
        assertThrows(ResourceNotFoundException.class, () -> taskService.create(new TaskCreateRequest(
                TaskType.PUTAWAY, 3, product.getId(), null, null, null, targetShelf.getId(), 9, 1, null, null, null, null
        ), dispatcherId));
        assertThrows(ReservationConflictException.class, () -> taskService.create(new TaskCreateRequest(
                TaskType.TRANSFER, 2, product.getId(), stock.inventoryItemId(), sourceShelf.getId(), 0, targetShelf.getId(), 1, 50, null, null, null, null
        ), dispatcherId));
        assertThrows(ResourceNotFoundException.class, () -> taskService.findById(99999L));
    }

    @Test
    void acceptCompleteCancelAndDeliveryOrderCancelEnforceRulesAndRebindReservations() {
        InboundResponse stock = inventoryService.receive(new InboundRequest(
                product.getId(), sourceShelf.getId(), 0, "BATCH-LC-1", LocalDate.of(2027, 12, 31), 10
        ), workerId);

        DeliveryOrderResponse order = deliveryOrderService.create(new DeliveryOrderCreateRequest(
                "DO-2026-002",
                "Béta Zrt.",
                LocalDate.of(2026, 12, 25),
                List.of(new DeliveryOrderItemRequest(product.getId(), null, 4))
        ), dispatcherId);

        TaskResponse picking = taskService.create(new TaskCreateRequest(
                TaskType.PICKING, 1, product.getId(), null, null, null, null, null,
                4, order.id(), workerId, "Komissiózás", null
        ), dispatcherId);

        // Another worker cannot accept a task assigned to workerId
        assertThrows(ForbiddenOperationException.class, () -> taskService.accept(picking.id(), dispatcherId));
        // Worker cannot cancel PENDING task
        assertThrows(ForbiddenOperationException.class, () -> taskService.cancel(picking.id(), "Mégse", workerId, Role.WORKER));

        TaskResponse accepted = taskService.accept(picking.id(), workerId);
        assertEquals(TaskStatus.IN_PROGRESS, accepted.status());
        assertNotNull(accepted.startedAt());

        // Foreign worker cannot complete; wrong shelf code fails with 400
        assertThrows(ForbiddenOperationException.class, () -> taskService.complete(
                picking.id(), new TaskCompleteRequest("S-F9-01", 4, null), dispatcherId, Role.WORKER
        ));
        assertThrows(IllegalArgumentException.class, () -> taskService.complete(
                picking.id(), new TaskCompleteRequest("ROSSZ-POLC", 4, null), workerId, Role.WORKER
        ));
        // Worker cancel requires reason
        assertThrows(IllegalArgumentException.class, () -> taskService.cancel(picking.id(), "  ", workerId, Role.WORKER));

        TaskResponse completed = taskService.complete(
                picking.id(), new TaskCompleteRequest("S-F9-01", 4, "Rendben"), workerId, Role.WORKER
        );
        assertEquals(TaskStatus.COMPLETED, completed.status());
        assertNotNull(completed.completedAt());
        assertEquals(DeliveryOrderStatus.PICKED, deliveryOrderService.findById(order.id()).status());
        assertEquals(6, inventoryItemRepository.findById(stock.inventoryItemId()).orElseThrow().getQuantity());
        assertThrows(InvalidTaskStateException.class, () -> taskService.accept(picking.id(), workerId));
        // Picking task cannot be created for already PICKED delivery order
        assertThrows(IllegalArgumentException.class, () -> taskService.create(new TaskCreateRequest(
                TaskType.PICKING, 1, product.getId(), null, null, null, null, null,
                1, order.id(), workerId, null, null
        ), dispatcherId));

        // Active picking task (2 units on S-F9-01 tier 0) + partial transfer (4 units) cancelled -> leaves 2 reserved
        DeliveryOrderResponse reboundOrder = deliveryOrderService.create(new DeliveryOrderCreateRequest(
                "DO-2026-REBIND", "Delta Kft.", LocalDate.of(2026, 12, 26),
                List.of(new DeliveryOrderItemRequest(product.getId(), null, 2))
        ), dispatcherId);
        TaskResponse pickingToRebind = taskService.create(new TaskCreateRequest(
                TaskType.PICKING, 1, product.getId(), null, null, null, null, null,
                2, reboundOrder.id(), workerId, "Átkötendő", null
        ), dispatcherId);
        assertEquals("S-F9-01", pickingToRebind.fromShelfCode());
        assertEquals(0, pickingToRebind.fromTierLevel());

        TaskResponse transfer = taskService.create(new TaskCreateRequest(
                TaskType.TRANSFER, 2, product.getId(), stock.inventoryItemId(),
                sourceShelf.getId(), 0, targetShelf.getId(), 1, 4, null, workerId, null, null
        ), dispatcherId);
        // Another full-item transfer while a TRANSFER reservation exists must fail with 409
        assertThrows(ReservationConflictException.class, () -> taskService.create(new TaskCreateRequest(
                TaskType.TRANSFER, 2, product.getId(), stock.inventoryItemId(),
                sourceShelf.getId(), 0, targetShelf.getId(), 2, 6, null, workerId, null, null
        ), dispatcherId));
        // Cancel by worker while IN_PROGRESS releases transfer reservation
        taskService.accept(transfer.id(), workerId);
        TaskResponse cancelledTransfer = taskService.cancel(transfer.id(), "Targoncahiba", workerId, Role.WORKER);
        assertEquals(TaskStatus.CANCELLED, cancelledTransfer.status());
        assertEquals(2, inventoryItemRepository.findById(stock.inventoryItemId()).orElseThrow().getReservedQuantity());

        // Full-item transfer (all 6 units) rebinds active PICKING reservation AND its task_line source shelf/tier!
        TaskResponse fullTransfer = taskService.create(new TaskCreateRequest(
                TaskType.TRANSFER, 2, product.getId(), stock.inventoryItemId(),
                sourceShelf.getId(), 0, targetShelf.getId(), 1, 6, null, null, null, null
        ), dispatcherId);
        taskService.accept(fullTransfer.id(), workerId);
        TaskResponse movedDone = taskService.complete(
                fullTransfer.id(), new TaskCompleteRequest("S-F9-02", 6, "Átrakva"), workerId, Role.WORKER
        );
        assertEquals(TaskStatus.COMPLETED, movedDone.status());
        assertEquals(0, inventoryItemRepository.findById(stock.inventoryItemId()).orElseThrow().getQuantity());

        Long movedItemId = inventoryItemRepository.findByShelfId(targetShelf.getId()).get(0).getId();
        assertEquals(6, inventoryItemRepository.findById(movedItemId).orElseThrow().getQuantity());
        assertEquals(2, inventoryItemRepository.findById(movedItemId).orElseThrow().getReservedQuantity());

        TaskResponse reboundPicking = taskService.findById(pickingToRebind.id());
        assertEquals("S-F9-02", reboundPicking.fromShelfCode());
        assertEquals(1, reboundPicking.fromTierLevel());
        assertEquals(movedItemId, reboundPicking.inventoryId());

        // Completing the rebound picking task now succeeds on the NEW shelf (S-F9-02)
        taskService.accept(pickingToRebind.id(), workerId);
        assertEquals(TaskStatus.COMPLETED, taskService.complete(
                pickingToRebind.id(), new TaskCompleteRequest("S-F9-02", 2, "Átkötött polcról"), workerId, Role.WORKER
        ).status());
        assertEquals(4, inventoryItemRepository.findById(movedItemId).orElseThrow().getQuantity());
        assertEquals(0, inventoryItemRepository.findById(movedItemId).orElseThrow().getReservedQuantity());

        // Scrap and Putaway task completion
        TaskResponse scrap = taskService.create(new TaskCreateRequest(
                TaskType.SCRAP, 3, product.getId(), movedItemId,
                targetShelf.getId(), 1, null, null, 1, null, workerId, null, null
        ), dispatcherId);
        taskService.accept(scrap.id(), workerId);
        assertEquals(TaskStatus.COMPLETED, taskService.complete(
                scrap.id(), new TaskCompleteRequest("S-F9-02", 1, "Sérült"), workerId, Role.WORKER
        ).status());
        assertEquals(3, inventoryItemRepository.findById(movedItemId).orElseThrow().getQuantity());

        TaskResponse putaway = taskService.create(new TaskCreateRequest(
                TaskType.PUTAWAY, 3, product.getId(), movedItemId,
                null, null, sourceShelf.getId(), 0, 1, null, workerId, null, null
        ), dispatcherId);
        taskService.accept(putaway.id(), workerId);
        assertEquals(TaskStatus.COMPLETED, taskService.complete(
                putaway.id(), new TaskCompleteRequest("S-F9-01", 1, null), workerId, Role.WORKER
        ).status());
        assertEquals(1, inventoryItemRepository.findById(stock.inventoryItemId()).orElseThrow().getQuantity());
        assertEquals(0, new BigDecimal("1.000").compareTo(
                shelfRepository.findById(sourceShelf.getId()).orElseThrow().getCurrentWeightKg()
        ));
        assertEquals(1, stockMovementRepository.findByTaskId(putaway.id()).stream()
                .filter(m -> m.getMovementType() == MovementType.INBOUND)
                .count());

        // Already PICKED delivery order cannot be cancelled
        assertThrows(IllegalArgumentException.class, () -> deliveryOrderService.cancel(order.id(), "Túl késő", dispatcherId));

        // DeliveryOrder cancel releases active reservations, cancels linked open tasks, and audits task cancel
        DeliveryOrderResponse orderToCancel = deliveryOrderService.create(new DeliveryOrderCreateRequest(
                "DO-2026-003", "Gamma Bt.", null,
                List.of(new DeliveryOrderItemRequest(product.getId(), null, 3))
        ), dispatcherId);
        assertEquals("f9_disp", orderToCancel.createdByUsername());
        TaskResponse openPick = taskService.create(new TaskCreateRequest(
                TaskType.PICKING, 1, product.getId(), null, null, null, null, null,
                3, orderToCancel.id(), null, null, null
        ), dispatcherId);
        assertEquals("f9_disp", openPick.createdByUsername());
        assertEquals(3, inventoryItemRepository.findById(movedItemId).orElseThrow().getReservedQuantity());

        DeliveryOrderResponse cancelledOrder = deliveryOrderService.cancel(orderToCancel.id(), "Vevő lemondta", dispatcherId);
        assertEquals(DeliveryOrderStatus.CANCELLED, cancelledOrder.status());
        TaskResponse cancelledLinkedTask = taskService.findById(openPick.id());
        assertEquals(TaskStatus.CANCELLED, cancelledLinkedTask.status());
        assertEquals(1, auditEventRepository.findByEntityTypeAndEntityId("TASK", openPick.id()).stream()
                .filter(e -> "CANCEL".equals(e.getAction()))
                .count());
        assertEquals(0, inventoryItemRepository.findById(movedItemId).orElseThrow().getReservedQuantity());
        assertEquals(0, stockReservationRepository.findByInventoryItemIdAndStatus(movedItemId, ReservationStatus.ACTIVE).size());
        assertThrows(IllegalArgumentException.class, () -> deliveryOrderService.cancel(orderToCancel.id(), "Ismét"));
        // Picking task cannot be created for CANCELLED delivery order
        assertThrows(IllegalArgumentException.class, () -> taskService.create(new TaskCreateRequest(
                TaskType.PICKING, 1, product.getId(), null, null, null, null, null,
                1, orderToCancel.id(), null, null, null
        ), dispatcherId));
    }

    @Test
    void enforcesExpiredPickingGuardPutawayCapacityDoValidationsAndTaskEdgeCases() {
        ProductEntity otherProduct = productRepository.save(new ProductEntity(
                "SKU-F9-02", "5994000000002", "Másik termék", null,
                new BigDecimal("1.000"), new BigDecimal("0.010000"), ZoneType.NORMAL, 1, true
        ));
        InboundResponse lotEarly = inventoryService.receive(new InboundRequest(
                product.getId(), sourceShelf.getId(), 0, "BATCH-EARLY", LocalDate.of(2027, 1, 1), 10
        ), workerId);
        InboundResponse lotLate = inventoryService.receive(new InboundRequest(
                product.getId(), sourceShelf.getId(), 1, "BATCH-LATE", LocalDate.of(2027, 12, 31), 5
        ), workerId);
        InboundResponse otherStock = inventoryService.receive(new InboundRequest(
                otherProduct.getId(), targetShelf.getId(), 0, "BATCH-OTHER", LocalDate.of(2027, 6, 1), 5
        ), workerId);
        Long lateLotId = lotRepository.findByProductIdAndLotNumber(product.getId(), "BATCH-LATE").orElseThrow().getId();
        Long otherLotId = lotRepository.findByProductIdAndLotNumber(otherProduct.getId(), "BATCH-OTHER").orElseThrow().getId();

        // 1) DO requestedLotId belonging to a different product must be rejected
        assertThrows(IllegalArgumentException.class, () -> deliveryOrderService.create(new DeliveryOrderCreateRequest(
                "DO-BAD-LOT", "Vevő", null,
                List.of(new DeliveryOrderItemRequest(product.getId(), otherLotId, 2))
        ), dispatcherId));

        // 2) DO with requestedLotId reserves strictly from that lot (even though BATCH-EARLY expires sooner)
        DeliveryOrderResponse specificLotOrder = deliveryOrderService.create(new DeliveryOrderCreateRequest(
                "DO-LOT-SPEC", "Vevő", null,
                List.of(new DeliveryOrderItemRequest(product.getId(), lateLotId, 4))
        ), dispatcherId);
        // Product not on DO must be rejected
        assertThrows(IllegalArgumentException.class, () -> taskService.create(new TaskCreateRequest(
                TaskType.PICKING, 1, otherProduct.getId(), null, null, null, null, null,
                1, specificLotOrder.id(), workerId, null, null
        ), dispatcherId));
        // Over-picking past DO ordered quantity must be rejected
        assertThrows(IllegalArgumentException.class, () -> taskService.create(new TaskCreateRequest(
                TaskType.PICKING, 1, product.getId(), null, null, null, null, null,
                5, specificLotOrder.id(), workerId, null, null
        ), dispatcherId));

        TaskResponse specificPick = taskService.create(new TaskCreateRequest(
                TaskType.PICKING, 1, product.getId(), null, null, null, null, null,
                3, specificLotOrder.id(), workerId, null, null
        ), dispatcherId);
        assertEquals(lotLate.inventoryItemId(), specificPick.inventoryId());
        assertEquals("f9_worker", specificPick.assignedToUsername());
        // Second picking task exceeding remaining DO quantity (4 - 3 = 1) must be rejected
        assertThrows(IllegalArgumentException.class, () -> taskService.create(new TaskCreateRequest(
                TaskType.PICKING, 1, product.getId(), null, null, null, null, null,
                2, specificLotOrder.id(), workerId, null, null
        ), dispatcherId));

        // 3) Completing a PICKING task whose reservation expired/was released fails with 409 without deducting stock
        TaskResponse acceptedPick = taskService.accept(specificPick.id(), workerId);
        assertEquals(acceptedPick.startedAt(), acceptedPick.updatedAt());
        Long resId = stockReservationRepository.findByInventoryItemIdAndStatus(
                lotLate.inventoryItemId(), ReservationStatus.ACTIVE
        ).get(0).getId();
        stockReservationService.release(resId);

        assertThrows(ReservationConflictException.class, () -> taskService.complete(
                specificPick.id(), new TaskCompleteRequest("S-F9-01", 3, "Lejárt"), workerId, Role.WORKER
        ));
        assertEquals(TaskStatus.IN_PROGRESS, taskService.findById(specificPick.id()).status());
        assertEquals(5, inventoryItemRepository.findById(lotLate.inventoryItemId()).orElseThrow().getQuantity());

        // Service-level cancel reason length guard (>500 chars)
        String tooLong = "a".repeat(501);
        assertThrows(IllegalArgumentException.class, () -> taskService.cancel(specificPick.id(), tooLong, dispatcherId, Role.DISPATCHER));
        assertThrows(IllegalArgumentException.class, () -> deliveryOrderService.cancel(specificLotOrder.id(), tooLong, dispatcherId));
        TaskResponse cancelledPick = taskService.cancel(specificPick.id(), "Megszakítva", dispatcherId, Role.DISPATCHER);
        assertNotNull(cancelledPick.updatedAt());

        // 4) PUTAWAY over capacity fails on completion with 409 ShelfCapacityExceededException
        TaskResponse hugePutaway = taskService.create(new TaskCreateRequest(
                TaskType.PUTAWAY, 3, product.getId(), null, null, null, targetShelf.getId(), 0, 500,
                null, workerId, null, List.of(new TaskLineRequest(null, lateLotId, null, null, targetShelf.getId(), 0, 500))
        ), dispatcherId);
        taskService.accept(hugePutaway.id(), workerId);
        assertThrows(ShelfCapacityExceededException.class, () -> taskService.complete(
                hugePutaway.id(), new TaskCompleteRequest("S-F9-02", 500, null), workerId, Role.WORKER
        ));

        // 5) Explicit inventoryId / lotId product mismatch & transfer destination guards
        assertThrows(IllegalArgumentException.class, () -> taskService.create(new TaskCreateRequest(
                TaskType.TRANSFER, 2, product.getId(), otherStock.inventoryItemId(),
                targetShelf.getId(), 0, sourceShelf.getId(), 2, 1, null, null, null, null
        ), dispatcherId));
        assertThrows(IllegalArgumentException.class, () -> taskService.create(new TaskCreateRequest(
                TaskType.SCRAP, 2, product.getId(), otherStock.inventoryItemId(),
                targetShelf.getId(), 0, null, null, 1, null, null, null, null
        ), dispatcherId));
        assertThrows(IllegalArgumentException.class, () -> taskService.create(new TaskCreateRequest(
                TaskType.PUTAWAY, 2, product.getId(), null, null, null, targetShelf.getId(), 0, 1,
                null, null, null, List.of(new TaskLineRequest(null, otherLotId, null, null, targetShelf.getId(), 0, 1))
        ), dispatcherId));
        assertThrows(IllegalArgumentException.class, () -> taskService.create(new TaskCreateRequest(
                TaskType.PUTAWAY, 2, product.getId(), otherStock.inventoryItemId(),
                null, null, targetShelf.getId(), 0, 1, null, null, null, null
        ), dispatcherId));
        // Same source & target location rejected on TRANSFER creation
        assertThrows(InvalidTransferException.class, () -> taskService.create(new TaskCreateRequest(
                TaskType.TRANSFER, 2, product.getId(), lotEarly.inventoryItemId(),
                sourceShelf.getId(), 0, sourceShelf.getId(), 0, 2, null, null, null, null
        ), dispatcherId));
        // Target capacity exceeded rejected on TRANSFER creation
        ShelfEntity tinyShelf = shelfRepository.save(new ShelfEntity(
                sourceShelf.getZone(), "S-TINY", StorageType.RACK, 1,
                new BigDecimal("2.000"), new BigDecimal("1.000000"), true
        ));
        assertThrows(ShelfCapacityExceededException.class, () -> taskService.create(new TaskCreateRequest(
                TaskType.TRANSFER, 2, product.getId(), lotEarly.inventoryItemId(),
                sourceShelf.getId(), 0, tinyShelf.getId(), 0, 5, null, null, null, null
        ), dispatcherId));

        // 6) Parallel full-item transfer when 100% of item is PICKING-reserved must be blocked
        DeliveryOrderResponse fullPickOrder = deliveryOrderService.create(new DeliveryOrderCreateRequest(
                "DO-FULL-RES", "Vevő", null,
                List.of(new DeliveryOrderItemRequest(product.getId(), lateLotId, 5))
        ), dispatcherId);
        taskService.create(new TaskCreateRequest(
                TaskType.PICKING, 1, product.getId(), null, null, null, null, null,
                5, fullPickOrder.id(), workerId, null, null
        ), dispatcherId);
        taskService.create(new TaskCreateRequest(
                TaskType.TRANSFER, 2, product.getId(), lotLate.inventoryItemId(),
                sourceShelf.getId(), 1, targetShelf.getId(), 1, 5, null, workerId, null, null
        ), dispatcherId);
        assertThrows(ReservationConflictException.class, () -> taskService.create(new TaskCreateRequest(
                TaskType.TRANSFER, 2, product.getId(), lotLate.inventoryItemId(),
                sourceShelf.getId(), 1, targetShelf.getId(), 2, 5, null, workerId, null, null
        ), dispatcherId));

        // Requesting more than available in requestedLot fails with InsufficientStockException
        DeliveryOrderResponse tooMuchForLot = deliveryOrderService.create(new DeliveryOrderCreateRequest(
                "DO-LOT-SHORT", "Vevő", null,
                List.of(new DeliveryOrderItemRequest(product.getId(), lateLotId, 1))
        ), dispatcherId);
        assertThrows(InsufficientStockException.class, () -> taskService.create(new TaskCreateRequest(
                TaskType.PICKING, 1, product.getId(), null, null, null, null, null,
                1, tooMuchForLot.id(), workerId, null, null
        ), dispatcherId));
    }

    @Test
    void supportsMultiProductTasksAndValidatesMissingProductOrQuantity() {
        ProductEntity secondProduct = productRepository.save(new ProductEntity(
                "SKU-F9-MULTI", "5994000000099", "Kábel", null,
                new BigDecimal("1.500"), new BigDecimal("0.015000"), ZoneType.NORMAL, 2, true
        ));

        InboundResponse stockOne = inventoryService.receive(new InboundRequest(
                product.getId(), sourceShelf.getId(), 0, "BATCH-MP-1", LocalDate.of(2027, 10, 1), 10
        ), workerId);
        InboundResponse stockTwo = inventoryService.receive(new InboundRequest(
                secondProduct.getId(), sourceShelf.getId(), 1, "BATCH-MP-2", LocalDate.of(2027, 11, 1), 8
        ), workerId);
        Long lotOneId = lotRepository.findByProductIdAndLotNumber(product.getId(), "BATCH-MP-1").orElseThrow().getId();
        Long lotTwoId = lotRepository.findByProductIdAndLotNumber(secondProduct.getId(), "BATCH-MP-2").orElseThrow().getId();

        // Missing productId or quantity when lines is null/empty -> IllegalArgumentException
        assertThrows(IllegalArgumentException.class, () -> taskService.create(new TaskCreateRequest(
                TaskType.TRANSFER, 2, null, stockOne.inventoryItemId(),
                sourceShelf.getId(), 0, targetShelf.getId(), 0, 2, null, workerId, null, null
        ), dispatcherId));
        assertThrows(IllegalArgumentException.class, () -> taskService.create(new TaskCreateRequest(
                TaskType.TRANSFER, 2, product.getId(), stockOne.inventoryItemId(),
                sourceShelf.getId(), 0, targetShelf.getId(), 0, null, null, workerId, null, List.of()
        ), dispatcherId));
        assertThrows(IllegalArgumentException.class, () -> taskService.create(new TaskCreateRequest(
                TaskType.TRANSFER, 2, product.getId(), stockOne.inventoryItemId(),
                sourceShelf.getId(), 0, targetShelf.getId(), 0, 0, null, workerId, null, null
        ), dispatcherId));
        // Non-positive line quantity or top-level quantity mismatching line sum -> IllegalArgumentException
        assertThrows(IllegalArgumentException.class, () -> taskService.create(new TaskCreateRequest(
                TaskType.TRANSFER, 2, null, null, null, null, null, null, null, null, workerId, null,
                List.of(new TaskLineRequest(stockOne.inventoryItemId(), null, null, null, targetShelf.getId(), 0, 0))
        ), dispatcherId));
        assertThrows(IllegalArgumentException.class, () -> taskService.create(new TaskCreateRequest(
                TaskType.TRANSFER, 2, null, null, null, null, null, null, 99, null, workerId, null,
                List.of(new TaskLineRequest(stockOne.inventoryItemId(), null, null, null, targetShelf.getId(), 0, 2))
        ), dispatcherId));

        // Multi-product PICKING task (productId=null, quantity=null) against a 2-product DeliveryOrder
        DeliveryOrderResponse multiOrder = deliveryOrderService.create(new DeliveryOrderCreateRequest(
                "DO-2026-MULTI", "Multi Kft.", LocalDate.of(2026, 12, 30),
                List.of(
                        new DeliveryOrderItemRequest(product.getId(), null, 3),
                        new DeliveryOrderItemRequest(secondProduct.getId(), null, 2)
                )
        ), dispatcherId);

        // Missing both inventoryId and lotId on multi-product picking line -> IllegalArgumentException
        assertThrows(IllegalArgumentException.class, () -> taskService.create(new TaskCreateRequest(
                TaskType.PICKING, 1, null, null, null, null, null, null, null, multiOrder.id(), workerId, null,
                List.of(new TaskLineRequest(null, null, null, null, null, null, 2))
        ), dispatcherId));

        TaskResponse multiPicking = taskService.create(new TaskCreateRequest(
                TaskType.PICKING, 1, null, null, null, null, null, null, null, multiOrder.id(), workerId,
                "Többtermékes kigyűjtés",
                List.of(
                        new TaskLineRequest(null, lotOneId, null, null, null, null, 3),
                        new TaskLineRequest(stockTwo.inventoryItemId(), null, null, null, null, null, 2)
                )
        ), dispatcherId);
        assertEquals(2, multiPicking.lines().size());
        assertEquals(5, multiPicking.quantity());
        assertEquals(product.getId(), multiPicking.productId());
        assertEquals(DeliveryOrderStatus.IN_PICKING, deliveryOrderService.findById(multiOrder.id()).status());

        taskService.accept(multiPicking.id(), workerId);
        // Completing with wrong total quantity (4 instead of 5) must fail
        assertThrows(IllegalArgumentException.class, () -> taskService.complete(
                multiPicking.id(), new TaskCompleteRequest("S-F9-01", 4, null), workerId, Role.WORKER
        ));
        TaskResponse completedMultiPicking = taskService.complete(
                multiPicking.id(), new TaskCompleteRequest("S-F9-01", 5, "Kész"), workerId, Role.WORKER
        );
        assertEquals(TaskStatus.COMPLETED, completedMultiPicking.status());
        assertEquals(DeliveryOrderStatus.PICKED, deliveryOrderService.findById(multiOrder.id()).status());
        assertEquals(7, inventoryItemRepository.findById(stockOne.inventoryItemId()).orElseThrow().getQuantity());
        assertEquals(6, inventoryItemRepository.findById(stockTwo.inventoryItemId()).orElseThrow().getQuantity());

        // Single-product picking with lines lacking inventoryId/lotId falls back to topLevelProduct
        DeliveryOrderResponse fallbackOrder = deliveryOrderService.create(new DeliveryOrderCreateRequest(
                "DO-2026-FALLBACK", "Fallback Kft.", null,
                List.of(new DeliveryOrderItemRequest(product.getId(), null, 1))
        ), dispatcherId);
        TaskResponse fallbackPicking = taskService.create(new TaskCreateRequest(
                TaskType.PICKING, 2, product.getId(), null, null, null, null, null, 1, fallbackOrder.id(), workerId, null,
                List.of(new TaskLineRequest(null, null, null, null, null, null, 1))
        ), dispatcherId);
        assertEquals(1, fallbackPicking.quantity());

        // Multi-product TRANSFER task (productId=null, quantity=null): 1 line via inventoryId, 1 line via lotId
        assertThrows(IllegalArgumentException.class, () -> taskService.create(new TaskCreateRequest(
                TaskType.TRANSFER, 2, null, null, null, null, null, null, null, null, workerId, null,
                List.of(new TaskLineRequest(null, null, null, null, targetShelf.getId(), 0, 1))
        ), dispatcherId));
        TaskResponse multiTransfer = taskService.create(new TaskCreateRequest(
                TaskType.TRANSFER, 2, null, null, null, null, null, null, null, null, workerId,
                "Többtermékes áthelyezés",
                List.of(
                        new TaskLineRequest(stockOne.inventoryItemId(), null, null, null, targetShelf.getId(), 0, 2),
                        new TaskLineRequest(null, lotTwoId, null, null, targetShelf.getId(), 1, 2)
                )
        ), dispatcherId);
        assertEquals(2, multiTransfer.lines().size());
        assertEquals(4, multiTransfer.quantity());
        taskService.accept(multiTransfer.id(), workerId);
        assertEquals(TaskStatus.COMPLETED, taskService.complete(
                multiTransfer.id(), new TaskCompleteRequest("S-F9-02", 4, "Átrakva"), workerId, Role.WORKER
        ).status());
        assertEquals(2, inventoryItemRepository.findByShelfId(targetShelf.getId()).size());

        // Multi-product PUTAWAY & SCRAP + unpaged query coverage
        assertThrows(IllegalArgumentException.class, () -> taskService.create(new TaskCreateRequest(
                TaskType.PUTAWAY, 3, null, null, null, null, null, null, null, null, workerId, null,
                List.of(new TaskLineRequest(null, null, null, null, targetShelf.getId(), 2, 1))
        ), dispatcherId));
        TaskResponse multiPutaway = taskService.create(new TaskCreateRequest(
                TaskType.PUTAWAY, 3, null, null, null, null, null, null, null, null, workerId, null,
                List.of(
                        new TaskLineRequest(null, lotOneId, null, null, targetShelf.getId(), 2, 1),
                        new TaskLineRequest(stockTwo.inventoryItemId(), null, null, null, targetShelf.getId(), 2, 1)
                )
        ), dispatcherId);
        assertEquals(2, multiPutaway.quantity());

        TaskResponse multiScrap = taskService.create(new TaskCreateRequest(
                TaskType.SCRAP, 4, null, null, null, null, null, null, null, null, workerId, null,
                List.of(
                        new TaskLineRequest(stockOne.inventoryItemId(), null, null, null, null, null, 1),
                        new TaskLineRequest(stockTwo.inventoryItemId(), null, null, null, null, null, 1)
                )
        ), dispatcherId);
        assertEquals(2, multiScrap.quantity());

        // Unpaged findAll and findMyTasks + empty filter branch coverage
        assertEquals(5, taskService.findAll(null, null, null, null, Pageable.unpaged()).content().size());
        assertEquals(3, taskService.findMyTasks(workerId, null, Pageable.unpaged()).content().size());
        assertEquals(0, taskService.findAll(TaskStatus.CANCELLED, null, null, null, PageRequest.of(0, 10)).totalElements());
    }
}

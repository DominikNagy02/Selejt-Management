package hu.unideb.inf.backend.service.audit;

import hu.unideb.inf.backend.model.entity.ProductEntity;
import hu.unideb.inf.backend.model.entity.ShelfEntity;
import hu.unideb.inf.backend.model.entity.StockMovementEntity;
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
import hu.unideb.inf.backend.service.masterdata.ProductService;
import hu.unideb.inf.backend.service.masterdata.ShelfService;
import hu.unideb.inf.backend.service.masterdata.WarehouseService;
import hu.unideb.inf.backend.service.masterdata.ZoneService;
import hu.unideb.inf.backend.service.task.DeliveryOrderService;
import hu.unideb.inf.backend.service.task.TaskService;
import hu.unideb.inf.core.dto.DeliveryOrderCreateRequest;
import hu.unideb.inf.core.dto.DeliveryOrderItemRequest;
import hu.unideb.inf.core.dto.DeliveryOrderResponse;
import hu.unideb.inf.core.dto.InboundRequest;
import hu.unideb.inf.core.dto.InboundResponse;
import hu.unideb.inf.core.dto.ProductRequest;
import hu.unideb.inf.core.dto.ScrapRequest;
import hu.unideb.inf.core.dto.ShelfRequest;
import hu.unideb.inf.core.dto.TaskCompleteRequest;
import hu.unideb.inf.core.dto.TaskCreateRequest;
import hu.unideb.inf.core.dto.TaskResponse;
import hu.unideb.inf.core.dto.TransferRequest;
import hu.unideb.inf.core.dto.WarehouseRequest;
import hu.unideb.inf.core.dto.ZoneRequest;
import hu.unideb.inf.core.enums.MovementType;
import hu.unideb.inf.core.enums.Role;
import hu.unideb.inf.core.enums.StorageType;
import hu.unideb.inf.core.enums.TaskType;
import hu.unideb.inf.core.enums.ZoneType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "wms.scheduling.enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@WithMockUser(roles = "ADMIN")
class AuditAndReportIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuditService auditService;

    @Autowired
    private InventoryService inventoryService;

    @Autowired
    private DeliveryOrderService deliveryOrderService;

    @Autowired
    private TaskService taskService;

    @Autowired
    private WarehouseService warehouseService;

    @Autowired
    private ZoneService zoneService;

    @Autowired
    private ShelfService shelfService;

    @Autowired
    private ProductService productService;

    @Autowired
    private StockMovementRepository stockMovementRepository;

    @Autowired
    private AuditEventRepository auditEventRepository;

    @Autowired
    private StockReservationRepository stockReservationRepository;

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

    @BeforeEach
    void setUp() {
        cleanUp();
        jdbcTemplate.update(
                "INSERT INTO users (username, password_hash, full_name, role, active, version, created_at, updated_at) "
                        + "VALUES ('f10_disp', 'hash', 'Dispatcher', 'DISPATCHER', true, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)"
        );
        jdbcTemplate.update(
                "INSERT INTO users (username, password_hash, full_name, role, active, version, created_at, updated_at) "
                        + "VALUES ('f10_worker', 'hash', 'Worker', 'WORKER', true, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)"
        );
        dispatcherId = jdbcTemplate.queryForObject("SELECT id FROM users WHERE username = 'f10_disp'", Long.class);
        workerId = jdbcTemplate.queryForObject("SELECT id FROM users WHERE username = 'f10_worker'", Long.class);
    }

    @AfterEach
    void tearDown() {
        cleanUp();
    }

    private void cleanUp() {
        stockMovementRepository.deleteAll();
        auditEventRepository.deleteAll();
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
        jdbcTemplate.update("DELETE FROM users WHERE username IN ('f10_disp', 'f10_worker')");
    }

    @Test
    void everyStockOperationWritesOneMovementAndLifecycleActionsWriteAuditEvents() {
        var wh = warehouseService.create(new WarehouseRequest("WH-F10-1", "Debrecen", "Cím", true));
        warehouseService.update(wh.id(), new WarehouseRequest("WH-F10-1", "Debrecen Központ", "Cím 2", true));
        var z = zoneService.create(new ZoneRequest(wh.id(), "Z-F10-N", "Normál", ZoneType.NORMAL, true));
        zoneService.update(z.id(), new ZoneRequest(wh.id(), "Z-F10-N", "Normál Zóna", ZoneType.NORMAL, true));
        var s1 = shelfService.create(new ShelfRequest(
                z.id(), "S-F10-01", StorageType.RACK, 3, new BigDecimal("200.000"), new BigDecimal("4.000000"), true
        ));
        var s2 = shelfService.create(new ShelfRequest(
                z.id(), "S-F10-02", StorageType.RACK, 3, new BigDecimal("200.000"), new BigDecimal("4.000000"), true
        ));
        shelfService.update(s2.id(), new ShelfRequest(
                z.id(), "S-F10-02", StorageType.RACK, 3, new BigDecimal("250.000"), new BigDecimal("4.000000"), true
        ));
        var prod = productService.create(new ProductRequest(
                "SKU-F10-1", "5996000000001", "Relé", "Leírás",
                new BigDecimal("1.000"), new BigDecimal("0.010000"), false, ZoneType.NORMAL, 10, true
        ));
        productService.update(prod.id(), new ProductRequest(
                "SKU-F10-1", "5996000000001", "Relé v2", "Leírás",
                new BigDecimal("1.000"), new BigDecimal("0.010000"), false, ZoneType.NORMAL, 10, true
        ));

        // 1) INBOUND -> 1 movement
        InboundResponse stock = inventoryService.receive(new InboundRequest(
                prod.id(), s1.id(), 0, "LOT-F10-1", LocalDate.of(2027, 12, 31), 20
        ), workerId);
        assertEquals(1, stockMovementRepository.count());
        assertEquals(1, stockMovementRepository.findByMovementType(MovementType.INBOUND).size());

        // 2) Direct TRANSFER -> +1 movement (total 2)
        InboundResponse moved = inventoryService.transfer(new TransferRequest(
                stock.inventoryItemId(), s1.id(), 0, s2.id(), 1, 5, "Átrendezés"
        ), workerId);
        assertEquals(2, stockMovementRepository.count());
        assertEquals(1, stockMovementRepository.findByMovementType(MovementType.TRANSFER).size());

        // 3) Direct SCRAP -> +1 movement with reason (total 3, empties s2 so picking pulls from s1 in 1 line)
        inventoryService.scrap(new ScrapRequest(moved.inventoryItemId(), 5, "Sérült burkolat"), dispatcherId);
        assertEquals(3, stockMovementRepository.count());
        StockMovementEntity scrapRow = stockMovementRepository.findByMovementType(MovementType.SCRAP).get(0);
        assertEquals("Sérült burkolat", scrapRow.getReason());
        assertEquals(dispatcherId, scrapRow.getPerformedBy());

        // 4) PICKING task lifecycle -> +1 PICKING movement (total 4)
        DeliveryOrderResponse order = deliveryOrderService.create(new DeliveryOrderCreateRequest(
                "DO-F10-001", "Alfa Kft.", LocalDate.of(2026, 12, 31),
                List.of(new DeliveryOrderItemRequest(prod.id(), null, 4))
        ), dispatcherId);
        TaskResponse picking = taskService.create(new TaskCreateRequest(
                TaskType.PICKING, 1, prod.id(), null, null, null, null, null, 4, order.id(), workerId, null, null
        ), dispatcherId);
        taskService.accept(picking.id(), workerId);
        taskService.complete(picking.id(), new TaskCompleteRequest("S-F10-01", 4, "Komissiózva"), workerId, Role.WORKER);
        assertEquals(4, stockMovementRepository.count());
        List<StockMovementEntity> pickingRows = stockMovementRepository.findByMovementType(MovementType.PICKING);
        assertEquals(1, pickingRows.size());
        assertEquals(picking.id(), pickingRows.get(0).getTask().getId());
        assertEquals(order.id(), pickingRows.get(0).getDeliveryOrder().getId());

        // 5) TRANSFER task -> +1 TRANSFER movement linked to task (no duplicate, total 5)
        TaskResponse transferTask = taskService.create(new TaskCreateRequest(
                TaskType.TRANSFER, 2, prod.id(), stock.inventoryItemId(),
                s1.id(), 0, s2.id(), 0, 3, null, workerId, null, null
        ), dispatcherId);
        taskService.accept(transferTask.id(), workerId);
        taskService.complete(transferTask.id(), new TaskCompleteRequest("S-F10-02", 3, "Task átrakás"), workerId, Role.WORKER);
        assertEquals(5, stockMovementRepository.count());
        assertEquals(1, stockMovementRepository.findByTaskId(transferTask.id()).size());

        // 6) SCRAP task -> +1 SCRAP movement linked to task (no duplicate, total 6)
        TaskResponse scrapTask = taskService.create(new TaskCreateRequest(
                TaskType.SCRAP, 3, prod.id(), stock.inventoryItemId(),
                s1.id(), 0, null, null, 2, null, workerId, null, null
        ), dispatcherId);
        taskService.accept(scrapTask.id(), workerId);
        taskService.complete(scrapTask.id(), new TaskCompleteRequest("S-F10-01", 2, "Beázott"), workerId, Role.WORKER);
        assertEquals(6, stockMovementRepository.count());
        assertEquals(1, stockMovementRepository.findByTaskId(scrapTask.id()).size());

        // Cancel a DO and deactivate master data -> audit events recorded, no extra movements
        DeliveryOrderResponse cancelledOrder = deliveryOrderService.create(new DeliveryOrderCreateRequest(
                "DO-F10-002", "Béta Kft.", null, List.of(new DeliveryOrderItemRequest(prod.id(), null, 1))
        ), dispatcherId);
        deliveryOrderService.cancel(cancelledOrder.id(), "Lemondás");
        assertEquals(6, stockMovementRepository.count());

        assertTrue(auditEventRepository.findByEntityType("WAREHOUSE").size() >= 2);
        assertTrue(auditEventRepository.findByEntityType("ZONE").size() >= 2);
        assertTrue(auditEventRepository.findByEntityType("SHELF").size() >= 3);
        assertTrue(auditEventRepository.findByEntityType("PRODUCT").size() >= 2);
        assertTrue(auditEventRepository.findByEntityTypeAndEntityId("TASK", picking.id()).size() == 3);
        assertTrue(auditEventRepository.findByEntityTypeAndEntityId("DELIVERY_ORDER", cancelledOrder.id()).size() == 2);

        // Guard: non-positive movement quantity and null performedBy rejected
        var lot = lotRepository.findByProductId(prod.id()).get(0);
        assertThrows(IllegalArgumentException.class, () -> auditService.recordMovement(
                new StockMovementCommand(MovementType.ADJUSTMENT, lot, null, null, null, null, null, 0, "Zero", null, null, workerId)
        ));
        assertThrows(NullPointerException.class, () -> auditService.recordMovement(
                new StockMovementCommand(MovementType.ADJUSTMENT, lot, null, null, null, null, null, 1, "No actor", null, null, null)
        ));
    }

    @Test
    void auditLogFiltersAndReportAggregationsReturnAccurateResultsViaRest() throws Exception {
        WarehouseEntity wh1 = warehouseRepository.save(new WarehouseEntity("WH-R-1", "Raktár 1", "Cím 1", true));
        WarehouseEntity wh2 = warehouseRepository.save(new WarehouseEntity("WH-R-2", "Raktár 2", "Cím 2", true));
        ZoneEntity z1Normal = zoneRepository.save(new ZoneEntity(wh1, "Z-R-N", "Normál", ZoneType.NORMAL, true));
        ZoneEntity z2Chilled = zoneRepository.save(new ZoneEntity(wh2, "Z-R-C", "Hűtött", ZoneType.CHILLED, true));
        ShelfEntity shelf1 = shelfRepository.save(new ShelfEntity(
                z1Normal, "S-R-01", StorageType.RACK, 2, new BigDecimal("500.000"), new BigDecimal("5.000000"), true
        ));
        ShelfEntity shelf2 = shelfRepository.save(new ShelfEntity(
                z1Normal, "S-R-02", StorageType.RACK, 2, new BigDecimal("500.000"), new BigDecimal("5.000000"), true
        ));
        ShelfEntity shelfChilled = shelfRepository.save(new ShelfEntity(
                z2Chilled, "S-R-03", StorageType.RACK, 2, new BigDecimal("500.000"), new BigDecimal("5.000000"), true
        ));
        ProductEntity prodA = productRepository.save(new ProductEntity(
                "SKU-R-A", "5997000000001", "Csavar A", null,
                new BigDecimal("1.000"), new BigDecimal("0.010000"), ZoneType.NORMAL, 15, true
        ));
        ProductEntity prodB = productRepository.save(new ProductEntity(
                "SKU-R-B", "5997000000002", "Tej B", null,
                new BigDecimal("1.000"), new BigDecimal("0.010000"), ZoneType.CHILLED, 5, true
        ));
        productRepository.save(new ProductEntity(
                "SKU-R-INACTIVE", "5997000000003", "Inaktív", null,
                new BigDecimal("1.000"), new BigDecimal("0.010000"), ZoneType.NORMAL, 5, false
        ));

        Instant before = Instant.now().minusSeconds(10);
        InboundResponse stockA = inventoryService.receive(new InboundRequest(
                prodA.getId(), shelf1.getId(), 0, "LOT-R-A", LocalDate.of(2027, 12, 31), 20
        ), workerId);
        inventoryService.receive(new InboundRequest(
                prodB.getId(), shelfChilled.getId(), 0, "LOT-R-B", LocalDate.of(2027, 6, 30), 10
        ), workerId);
        inventoryService.transfer(new TransferRequest(
                stockA.inventoryItemId(), shelf1.getId(), 0, shelf2.getId(), 0, 4, "Belső mozgás"
        ), workerId);
        inventoryService.scrap(new ScrapRequest(stockA.inventoryItemId(), 2, "Hibás darab"), dispatcherId);

        // Create an active reservation of 5 units on prodA -> total=18, reserved=5, available=13 (< minStock=15 -> belowMinimum=true)
        DeliveryOrderResponse order = deliveryOrderService.create(new DeliveryOrderCreateRequest(
                "DO-R-001", "Partner Zrt.", null, List.of(new DeliveryOrderItemRequest(prodA.getId(), null, 5))
        ), dispatcherId);
        TaskResponse openTask = taskService.create(new TaskCreateRequest(
                TaskType.PICKING, 1, prodA.getId(), null, null, null, null, null, 5, order.id(), workerId, null, null
        ), dispatcherId);
        Instant after = Instant.now().plusSeconds(10);

        Long lotAId = lotRepository.findByProductIdAndLotNumber(prodA.getId(), "LOT-R-A").orElseThrow().getId();

        // Audit log: unfiltered + paginated
        mockMvc.perform(get("/api/v1/audit-log")
                        .param("page", "0")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4))
                .andExpect(jsonPath("$.content.length()").value(2));

        // Audit log: combined filters (movementType, productId, lotId, shelfId, performedBy, from, to)
        mockMvc.perform(get("/api/v1/audit-log")
                        .param("movementType", "TRANSFER")
                        .param("productId", prodA.getId().toString())
                        .param("lotId", lotAId.toString())
                        .param("shelfId", shelf2.getId().toString())
                        .param("performedBy", workerId.toString())
                        .param("from", before.toString())
                        .param("to", after.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].fromShelfCode").value("S-R-01"))
                .andExpect(jsonPath("$.content[0].toShelfCode").value("S-R-02"))
                .andExpect(jsonPath("$.content[0].performedByUsername").value("f10_worker"));

        // Audit log: time-range only + invalid time range -> 400
        mockMvc.perform(get("/api/v1/audit-log")
                        .param("from", before.toString())
                        .param("to", after.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(4));

        mockMvc.perform(get("/api/v1/audit-log")
                        .param("from", after.toString())
                        .param("to", before.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/invalid-parameter"));

        // Audit events endpoint (case-insensitive entityType filter)
        mockMvc.perform(get("/api/v1/audit-log/events")
                        .param("entityType", "task")
                        .param("entityId", openTask.id().toString())
                        .param("performedBy", dispatcherId.toString())
                        .param("from", before.toString())
                        .param("to", after.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].entityType").value("TASK"))
                .andExpect(jsonPath("$.content[0].action").value("CREATED"))
                .andExpect(jsonPath("$.content[0].performedByUsername").value("f10_disp"));

        // Inventory summary: unfiltered (active products only, sorted by SKU)
        mockMvc.perform(get("/api/v1/reports/inventory-summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].productSku").value("SKU-R-A"))
                .andExpect(jsonPath("$[0].totalQuantity").value(18))
                .andExpect(jsonPath("$[0].reservedQuantity").value(5))
                .andExpect(jsonPath("$[0].availableQuantity").value(13))
                .andExpect(jsonPath("$[0].belowMinimum").value(true))
                .andExpect(jsonPath("$[1].productSku").value("SKU-R-B"))
                .andExpect(jsonPath("$[1].totalQuantity").value(10))
                .andExpect(jsonPath("$[1].availableQuantity").value(10))
                .andExpect(jsonPath("$[1].belowMinimum").value(false));

        // Inventory summary: belowMinimumOnly + warehouseId + zoneType
        mockMvc.perform(get("/api/v1/reports/inventory-summary")
                        .param("warehouseId", wh1.getId().toString())
                        .param("zoneType", "NORMAL")
                        .param("belowMinimumOnly", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].productSku").value("SKU-R-A"));

        // Movement history report: full aggregation
        mockMvc.perform(get("/api/v1/reports/movement-history")
                        .param("from", before.toString())
                        .param("to", after.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalMovements").value(4))
                .andExpect(jsonPath("$.totalQuantity").value(36))
                .andExpect(jsonPath("$.totalsByType.INBOUND.count").value(2))
                .andExpect(jsonPath("$.totalsByType.INBOUND.totalQuantity").value(30))
                .andExpect(jsonPath("$.totalsByType.TRANSFER.count").value(1))
                .andExpect(jsonPath("$.totalsByType.TRANSFER.totalQuantity").value(4))
                .andExpect(jsonPath("$.totalsByType.SCRAP.count").value(1))
                .andExpect(jsonPath("$.totalsByType.SCRAP.totalQuantity").value(2))
                .andExpect(jsonPath("$.movements.totalElements").value(4));

        // Movement history report: filtered by productId and movementType
        mockMvc.perform(get("/api/v1/reports/movement-history")
                        .param("movementType", "INBOUND")
                        .param("productId", prodB.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalMovements").value(1))
                .andExpect(jsonPath("$.totalQuantity").value(10));

        // Unpaged audit events & movements + taskId filter coverage
        assertEquals(1, auditService.findEvents("TASK", openTask.id(), dispatcherId, before, after,
                org.springframework.data.domain.Pageable.unpaged()).content().size());
        assertEquals(4, auditService.findMovements(null, null, null, null, null, null, before, after,
                org.springframework.data.domain.Pageable.unpaged()).content().size());
        assertEquals(0, auditService.findMovements(null, null, null, null, openTask.id(), null, null, null,
                org.springframework.data.domain.PageRequest.of(0, 10, org.springframework.data.domain.Sort.by("id")))
                .totalElements());
    }
}

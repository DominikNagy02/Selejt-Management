package hu.unideb.inf.backend.service.task;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import hu.unideb.inf.backend.model.entity.InventoryItemEntity;
import hu.unideb.inf.backend.model.entity.ProductEntity;
import hu.unideb.inf.backend.model.entity.ShelfEntity;
import hu.unideb.inf.backend.model.entity.StockReservationEntity;
import hu.unideb.inf.backend.model.entity.TaskEntity;
import hu.unideb.inf.backend.model.entity.WarehouseEntity;
import hu.unideb.inf.backend.model.entity.ZoneEntity;
import hu.unideb.inf.backend.repository.DeliveryOrderLineRepository;
import hu.unideb.inf.backend.repository.DeliveryOrderRepository;
import hu.unideb.inf.backend.repository.InventoryItemRepository;
import hu.unideb.inf.backend.repository.LotRepository;
import hu.unideb.inf.backend.repository.ProductRepository;
import hu.unideb.inf.backend.repository.ShelfRepository;
import hu.unideb.inf.backend.repository.StockReservationRepository;
import hu.unideb.inf.backend.repository.TaskLineRepository;
import hu.unideb.inf.backend.repository.TaskRepository;
import hu.unideb.inf.backend.repository.WarehouseRepository;
import hu.unideb.inf.backend.repository.ZoneRepository;
import hu.unideb.inf.backend.security.JwtTokenService;
import hu.unideb.inf.backend.service.inventory.InventoryService;
import hu.unideb.inf.backend.service.reservation.StockReservationService;
import hu.unideb.inf.core.dto.InboundRequest;
import hu.unideb.inf.core.dto.InboundResponse;
import hu.unideb.inf.core.enums.DeliveryOrderStatus;
import hu.unideb.inf.core.enums.ReservationStatus;
import hu.unideb.inf.core.enums.Role;
import hu.unideb.inf.core.enums.StorageType;
import hu.unideb.inf.core.enums.TaskStatus;
import hu.unideb.inf.core.enums.ZoneType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "wms.scheduling.enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TaskLifecycleIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private InventoryService inventoryService;

    @Autowired
    private StockReservationService stockReservationService;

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
    private Long workerOneId;
    private Long workerTwoId;
    private String dispatcherBearer;
    private String workerOneBearer;
    private String workerTwoBearer;
    private ShelfEntity sourceShelf;
    private ProductEntity product;

    @BeforeEach
    void setUp() {
        cleanUp();
        jdbcTemplate.update(
                "INSERT INTO users (username, password_hash, full_name, role, active, version, created_at, updated_at) "
                        + "VALUES ('f9_e2e_disp', 'hash', 'Dispatcher', 'DISPATCHER', true, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)"
        );
        jdbcTemplate.update(
                "INSERT INTO users (username, password_hash, full_name, role, active, version, created_at, updated_at) "
                        + "VALUES ('f9_e2e_w1', 'hash', 'Worker 1', 'WORKER', true, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)"
        );
        jdbcTemplate.update(
                "INSERT INTO users (username, password_hash, full_name, role, active, version, created_at, updated_at) "
                        + "VALUES ('f9_e2e_w2', 'hash', 'Worker 2', 'WORKER', true, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)"
        );
        dispatcherId = jdbcTemplate.queryForObject("SELECT id FROM users WHERE username = 'f9_e2e_disp'", Long.class);
        workerOneId = jdbcTemplate.queryForObject("SELECT id FROM users WHERE username = 'f9_e2e_w1'", Long.class);
        workerTwoId = jdbcTemplate.queryForObject("SELECT id FROM users WHERE username = 'f9_e2e_w2'", Long.class);
        dispatcherBearer = "Bearer " + jwtTokenService.generateToken("f9_e2e_disp", Role.DISPATCHER);
        workerOneBearer = "Bearer " + jwtTokenService.generateToken("f9_e2e_w1", Role.WORKER);
        workerTwoBearer = "Bearer " + jwtTokenService.generateToken("f9_e2e_w2", Role.WORKER);

        WarehouseEntity wh = warehouseRepository.save(new WarehouseEntity("WH-LC-01", "Debrecen", "Cím", true));
        ZoneEntity zone = zoneRepository.save(new ZoneEntity(wh, "Z-LC-N", "Normál", ZoneType.NORMAL, true));
        sourceShelf = shelfRepository.save(new ShelfEntity(
                zone, "S-LC-01", StorageType.RACK, 3,
                new BigDecimal("200.000"), new BigDecimal("4.000000"), true
        ));
        product = productRepository.save(new ProductEntity(
                "SKU-LC-01", "5995000000001", "Érzékelő", null,
                new BigDecimal("2.000"), new BigDecimal("0.050000"), ZoneType.NORMAL, 2, true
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
        jdbcTemplate.update("DELETE FROM users WHERE username IN ('f9_e2e_disp', 'f9_e2e_w1', 'f9_e2e_w2')");
    }

    @Test
    void pickingTaskLifecyclePendingToInProgressToCompletedViaRest() throws Exception {
        InboundResponse stock = inventoryService.receive(new InboundRequest(
                product.getId(), sourceShelf.getId(), 0, "BATCH-LC-E2E", LocalDate.of(2027, 12, 31), 10
        ), workerOneId);

        Long orderId = createDeliveryOrder("DO-LC-001", 4);
        Long taskId = createPickingTask(orderId, 4, workerOneId);

        InventoryItemEntity afterReserve = inventoryItemRepository.findById(stock.inventoryItemId()).orElseThrow();
        assertEquals(10, afterReserve.getQuantity());
        assertEquals(4, afterReserve.getReservedQuantity());
        assertEquals(6, stockReservationService.availableQuantityForProduct(product.getId(), null));
        assertEquals(DeliveryOrderStatus.IN_PICKING, deliveryOrderRepository.findById(orderId).orElseThrow().getStatus());

        mockMvc.perform(get("/api/v1/tasks/my-tasks")
                        .header(HttpHeaders.AUTHORIZATION, workerOneBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(taskId))
                .andExpect(jsonPath("$.content[0].status").value("PENDING"));

        mockMvc.perform(post("/api/v1/tasks/{id}/accept", taskId)
                        .header(HttpHeaders.AUTHORIZATION, workerOneBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.assignedToId").value(workerOneId))
                .andExpect(jsonPath("$.startedAt").isNotEmpty());

        mockMvc.perform(post("/api/v1/tasks/{id}/complete", taskId)
                        .header(HttpHeaders.AUTHORIZATION, workerOneBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"scannedShelfCode":"S-LC-01","completedQuantity":4,"note":"Kigyűjtve"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.completedAt").isNotEmpty())
                .andExpect(jsonPath("$.note").value("Kigyűjtve"));

        InventoryItemEntity afterComplete = inventoryItemRepository.findById(stock.inventoryItemId()).orElseThrow();
        assertEquals(6, afterComplete.getQuantity());
        assertEquals(0, afterComplete.getReservedQuantity());
        assertEquals(6, stockReservationService.availableQuantityForProduct(product.getId(), null));

        ShelfEntity updatedShelf = shelfRepository.findById(sourceShelf.getId()).orElseThrow();
        assertEquals(0, new BigDecimal("12.000").compareTo(updatedShelf.getCurrentWeightKg()));
        assertEquals(0, new BigDecimal("0.300000").compareTo(updatedShelf.getCurrentVolumeM3()));

        assertEquals(DeliveryOrderStatus.PICKED, deliveryOrderRepository.findById(orderId).orElseThrow().getStatus());
        List<StockReservationEntity> reservations = stockReservationRepository.findAll();
        assertEquals(1, reservations.size());
        assertEquals(ReservationStatus.CONSUMED, reservations.get(0).getStatus());

        // Completed task cannot transition again
        mockMvc.perform(post("/api/v1/tasks/{id}/cancel", taskId)
                        .header(HttpHeaders.AUTHORIZATION, dispatcherBearer))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/invalid-task-state"));
    }

    @Test
    void wrongShelfCodeAndForeignWorkerAreRejectedWithoutModifyingStock() throws Exception {
        InboundResponse stock = inventoryService.receive(new InboundRequest(
                product.getId(), sourceShelf.getId(), 0, "BATCH-LC-ERR", LocalDate.of(2027, 12, 31), 10
        ), workerOneId);

        Long orderId = createDeliveryOrder("DO-LC-002", 3);
        Long taskId = createPickingTask(orderId, 3, workerOneId);

        // Foreign worker cannot accept task assigned to workerOneId
        mockMvc.perform(post("/api/v1/tasks/{id}/accept", taskId)
                        .header(HttpHeaders.AUTHORIZATION, workerTwoBearer))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/forbidden-operation"));
        assertEquals(TaskStatus.PENDING, taskRepository.findById(taskId).orElseThrow().getStatus());

        // Assigned worker cannot cancel while PENDING
        mockMvc.perform(post("/api/v1/tasks/{id}/cancel", taskId)
                        .header(HttpHeaders.AUTHORIZATION, workerOneBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason":"Még nem kezdtem el"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/forbidden-operation"));

        // Assigned worker accepts task -> IN_PROGRESS
        mockMvc.perform(post("/api/v1/tasks/{id}/accept", taskId)
                        .header(HttpHeaders.AUTHORIZATION, workerOneBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));

        // Foreign worker cannot complete or cancel IN_PROGRESS task
        mockMvc.perform(post("/api/v1/tasks/{id}/complete", taskId)
                        .header(HttpHeaders.AUTHORIZATION, workerTwoBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"scannedShelfCode":"S-LC-01","completedQuantity":3}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/forbidden-operation"));

        mockMvc.perform(post("/api/v1/tasks/{id}/cancel", taskId)
                        .header(HttpHeaders.AUTHORIZATION, workerTwoBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason":"Idegen kísérlet"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/forbidden-operation"));

        // Wrong shelf barcode is rejected with 400 and leaves stock/reservation untouched
        mockMvc.perform(post("/api/v1/tasks/{id}/complete", taskId)
                        .header(HttpHeaders.AUTHORIZATION, workerOneBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"scannedShelfCode":"S-WRONG-99","completedQuantity":3}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/invalid-parameter"));

        // Mismatched completedQuantity (both smaller and larger than expected 3) is rejected with 400 and rolls back
        mockMvc.perform(post("/api/v1/tasks/{id}/complete", taskId)
                        .header(HttpHeaders.AUTHORIZATION, workerOneBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"scannedShelfCode":"S-LC-01","completedQuantity":2}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/invalid-parameter"));

        mockMvc.perform(post("/api/v1/tasks/{id}/complete", taskId)
                        .header(HttpHeaders.AUTHORIZATION, workerOneBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"scannedShelfCode":"S-LC-01","completedQuantity":5}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/invalid-parameter"));

        // Worker cancel without reason is rejected with 400
        mockMvc.perform(post("/api/v1/tasks/{id}/cancel", taskId)
                        .header(HttpHeaders.AUTHORIZATION, workerOneBearer))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/invalid-parameter"));

        TaskEntity unchangedTask = taskRepository.findById(taskId).orElseThrow();
        assertEquals(TaskStatus.IN_PROGRESS, unchangedTask.getStatus());

        InventoryItemEntity unchangedItem = inventoryItemRepository.findById(stock.inventoryItemId()).orElseThrow();
        assertEquals(10, unchangedItem.getQuantity());
        assertEquals(3, unchangedItem.getReservedQuantity());
        assertEquals(7, stockReservationService.availableQuantityForProduct(product.getId(), null));
        assertTrue(stockReservationRepository.findByInventoryItemIdAndStatus(
                stock.inventoryItemId(), ReservationStatus.ACTIVE
        ).size() == 1);
    }

    @Test
    void cancellingTaskAndDeliveryOrderRestoresAvailableStock() throws Exception {
        InboundResponse stock = inventoryService.receive(new InboundRequest(
                product.getId(), sourceShelf.getId(), 0, "BATCH-LC-CANCEL", LocalDate.of(2027, 12, 31), 10
        ), workerOneId);

        Long firstOrderId = createDeliveryOrder("DO-LC-003", 4);
        Long firstTaskId = createPickingTask(firstOrderId, 4, workerOneId);
        assertEquals(6, stockReservationService.availableQuantityForProduct(product.getId(), null));

        mockMvc.perform(post("/api/v1/tasks/{id}/accept", firstTaskId)
                        .header(HttpHeaders.AUTHORIZATION, workerOneBearer))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/tasks/{id}/cancel", firstTaskId)
                        .header(HttpHeaders.AUTHORIZATION, workerOneBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason":"Sérült csomagolás"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        InventoryItemEntity afterTaskCancel = inventoryItemRepository.findById(stock.inventoryItemId()).orElseThrow();
        assertEquals(10, afterTaskCancel.getQuantity());
        assertEquals(0, afterTaskCancel.getReservedQuantity());
        assertEquals(10, stockReservationService.availableQuantityForProduct(product.getId(), null));
        assertEquals("Sérült csomagolás", taskRepository.findById(firstTaskId).orElseThrow().getCancelReason());
        assertEquals(0, stockReservationRepository.findByInventoryItemIdAndStatus(
                stock.inventoryItemId(), ReservationStatus.ACTIVE
        ).size());

        // All 10 units can now be reserved again for a new delivery order
        Long secondOrderId = createDeliveryOrder("DO-LC-004", 10);
        Long secondTaskId = createPickingTask(secondOrderId, 10, null);
        assertEquals(0, stockReservationService.availableQuantityForProduct(product.getId(), null));
        assertEquals(10, inventoryItemRepository.findById(stock.inventoryItemId()).orElseThrow().getReservedQuantity());

        // Cancelling the delivery order via REST releases reservations and cancels its open task
        mockMvc.perform(post("/api/v1/delivery-orders/{id}/cancel", secondOrderId)
                        .header(HttpHeaders.AUTHORIZATION, dispatcherBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"reason":"Vevői lemondás"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        Long cancelActorId = jdbcTemplate.queryForObject(
                "SELECT performed_by FROM audit_events WHERE entity_type = 'DELIVERY_ORDER' AND entity_id = ? AND action = 'CANCEL'",
                Long.class,
                secondOrderId
        );
        assertEquals(dispatcherId, cancelActorId);

        Long cascadedTaskCancelActor = jdbcTemplate.queryForObject(
                "SELECT performed_by FROM audit_events WHERE entity_type = 'TASK' AND entity_id = ? AND action = 'CANCEL'",
                Long.class,
                secondTaskId
        );
        assertEquals(dispatcherId, cascadedTaskCancelActor);

        assertEquals(TaskStatus.CANCELLED, taskRepository.findById(secondTaskId).orElseThrow().getStatus());
        InventoryItemEntity afterOrderCancel = inventoryItemRepository.findById(stock.inventoryItemId()).orElseThrow();
        assertEquals(10, afterOrderCancel.getQuantity());
        assertEquals(0, afterOrderCancel.getReservedQuantity());
        assertEquals(10, stockReservationService.availableQuantityForProduct(product.getId(), null));
        assertEquals(0, stockReservationRepository.findByInventoryItemIdAndStatus(
                stock.inventoryItemId(), ReservationStatus.ACTIVE
        ).size());
    }

    private Long createDeliveryOrder(String doNumber, int quantity) throws Exception {
        String body = """
                {
                  "doNumber": "%s",
                  "customerName": "Teszt Partner Kft.",
                  "dueDate": "2026-12-31",
                  "items": [{"productId": %d, "requestedQuantity": %d}]
                }
                """.formatted(doNumber, product.getId(), quantity);
        MvcResult result = mockMvc.perform(post("/api/v1/delivery-orders")
                        .header(HttpHeaders.AUTHORIZATION, dispatcherBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("id").asLong();
    }

    private Long createPickingTask(Long orderId, int quantity, Long assignedToId) throws Exception {
        String assignedField = assignedToId != null ? ", \"assignedToId\": " + assignedToId : "";
        String body = """
                {
                  "taskType": "PICKING",
                  "priority": 1,
                  "productId": %d,
                  "quantity": %d,
                  "deliveryOrderId": %d%s
                }
                """.formatted(product.getId(), quantity, orderId, assignedField);
        MvcResult result = mockMvc.perform(post("/api/v1/tasks")
                        .header(HttpHeaders.AUTHORIZATION, dispatcherBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("id").asLong();
    }
}

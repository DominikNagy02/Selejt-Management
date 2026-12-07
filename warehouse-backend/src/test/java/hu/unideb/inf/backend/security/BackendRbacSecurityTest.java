package hu.unideb.inf.backend.security;

import hu.unideb.inf.backend.config.ClockConfig;
import hu.unideb.inf.backend.config.SecurityConfig;
import hu.unideb.inf.backend.controller.AuditLogController;
import hu.unideb.inf.backend.controller.DeliveryOrderController;
import hu.unideb.inf.backend.controller.GlobalExceptionHandler;
import hu.unideb.inf.backend.controller.InventoryController;
import hu.unideb.inf.backend.controller.ProductController;
import hu.unideb.inf.backend.controller.ReportController;
import hu.unideb.inf.backend.controller.ShelfController;
import hu.unideb.inf.backend.controller.TaskController;
import hu.unideb.inf.backend.controller.WarehouseController;
import hu.unideb.inf.backend.controller.ZoneController;
import hu.unideb.inf.backend.security.AuthenticatedUserProvider.AuthenticatedActor;
import hu.unideb.inf.backend.service.audit.AuditEventResponse;
import hu.unideb.inf.backend.service.audit.AuditService;
import hu.unideb.inf.backend.service.inventory.InventoryService;
import hu.unideb.inf.backend.service.masterdata.ProductService;
import hu.unideb.inf.backend.service.masterdata.ShelfService;
import hu.unideb.inf.backend.service.masterdata.WarehouseService;
import hu.unideb.inf.backend.service.masterdata.ZoneService;
import hu.unideb.inf.backend.service.report.InventoryPdfExportService;
import hu.unideb.inf.backend.service.report.MovementHistoryReportResponse;
import hu.unideb.inf.backend.service.report.ReportService;
import hu.unideb.inf.backend.service.suggestion.ShelfSuggestionService;
import hu.unideb.inf.backend.service.task.DeliveryOrderService;
import hu.unideb.inf.backend.service.task.TaskService;
import hu.unideb.inf.core.dto.AuditLogResponse;
import hu.unideb.inf.core.dto.DeliveryOrderResponse;
import hu.unideb.inf.core.dto.InboundResponse;
import hu.unideb.inf.core.dto.InventorySummaryItemDto;
import hu.unideb.inf.core.dto.PageResponse;
import hu.unideb.inf.core.dto.ProductResponse;
import hu.unideb.inf.core.dto.ShelfResponse;
import hu.unideb.inf.core.dto.TaskResponse;
import hu.unideb.inf.core.dto.WarehouseResponse;
import hu.unideb.inf.core.dto.ZoneResponse;
import hu.unideb.inf.core.enums.DeliveryOrderStatus;
import hu.unideb.inf.core.enums.InventoryStatus;
import hu.unideb.inf.core.enums.Role;
import hu.unideb.inf.core.enums.StorageType;
import hu.unideb.inf.core.enums.TaskStatus;
import hu.unideb.inf.core.enums.TaskType;
import hu.unideb.inf.core.enums.ZoneType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {
        WarehouseController.class,
        ZoneController.class,
        ShelfController.class,
        ProductController.class,
        InventoryController.class,
        DeliveryOrderController.class,
        TaskController.class,
        AuditLogController.class,
        ReportController.class
})
@Import({SecurityConfig.class, GlobalExceptionHandler.class, ClockConfig.class})
@ActiveProfiles("test")
class BackendRbacSecurityTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

    private static final String WAREHOUSE_BODY = """
            {"code":"WH-01","name":"Debrecen","address":"Kassai út 26.","active":true}
            """;
    private static final String ZONE_BODY = """
            {"warehouseId":1,"code":"Z-01","name":"Normál","zoneType":"NORMAL","active":true}
            """;
    private static final String SHELF_BODY = """
            {"zoneId":1,"code":"S-01","storageType":"RACK","maxTiers":3,"maxWeightKg":500.000,"maxVolumeM3":2.000000,"active":true}
            """;
    private static final String PRODUCT_BODY = """
            {"sku":"SKU-1","barcode":"5991234567890","name":"Termék","description":"Leírás","unitWeightKg":1.000,"unitVolumeM3":0.010000,"requiresExpiry":false,"requiredZoneType":"NORMAL","minStockLevel":5,"active":true}
            """;
    private static final String INBOUND_BODY = """
            {"productId":1,"shelfId":1,"tierLevel":0,"batchNumber":"LOT-1","expirationDate":"2027-12-31","quantity":10}
            """;
    private static final String TRANSFER_BODY = """
            {"inventoryId":1,"fromShelfId":1,"fromTierLevel":0,"toShelfId":2,"toTierLevel":0,"quantity":5,"reason":"Átrendezés"}
            """;
    private static final String SCRAP_BODY = """
            {"inventoryId":1,"quantity":2,"reason":"Sérült"}
            """;
    private static final String DO_BODY = """
            {"doNumber":"DO-1","customerName":"Alfa Kft.","dueDate":"2026-12-31","items":[{"productId":1,"requestedQuantity":5}]}
            """;
    private static final String TASK_CREATE_BODY = """
            {"taskType":"PICKING","priority":1,"productId":1,"quantity":5,"deliveryOrderId":1,"assignedToId":3}
            """;
    private static final String TASK_COMPLETE_BODY = """
            {"scannedShelfCode":"S-01","completedQuantity":5,"note":"Rendben"}
            """;
    private static final String CANCEL_BODY = """
            {"reason":"Indoklás"}
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenService jwtTokenService;

    @MockBean
    private WarehouseService warehouseService;

    @MockBean
    private ZoneService zoneService;

    @MockBean
    private ShelfService shelfService;

    @MockBean
    private ProductService productService;

    @MockBean
    private InventoryService inventoryService;

    @MockBean
    private ShelfSuggestionService shelfSuggestionService;

    @MockBean
    private DeliveryOrderService deliveryOrderService;

    @MockBean
    private TaskService taskService;

    @MockBean
    private AuditService auditService;

    @MockBean
    private ReportService reportService;

    @MockBean
    private InventoryPdfExportService inventoryPdfExportService;

    @MockBean
    private AuthenticatedUserProvider authenticatedUserProvider;

    private String adminBearer;
    private String dispatcherBearer;
    private String workerBearer;

    @BeforeEach
    void setUp() {
        adminBearer = "Bearer " + jwtTokenService.generateToken("admin", Role.ADMIN);
        dispatcherBearer = "Bearer " + jwtTokenService.generateToken("dispatcher", Role.DISPATCHER);
        workerBearer = "Bearer " + jwtTokenService.generateToken("worker", Role.WORKER);

        when(authenticatedUserProvider.requireCurrentActor())
                .thenReturn(new AuthenticatedActor(1L, "actor", Role.ADMIN));

        WarehouseResponse warehouse = new WarehouseResponse(1L, "WH-01", "Debrecen", "Cím", true, NOW, NOW);
        when(warehouseService.findAll(any(), any())).thenReturn(emptyPage());
        when(warehouseService.findById(anyLong())).thenReturn(warehouse);
        when(warehouseService.create(any())).thenReturn(warehouse);
        when(warehouseService.update(anyLong(), any())).thenReturn(warehouse);
        when(warehouseService.deactivate(anyLong())).thenReturn(warehouse);

        ZoneResponse zone = new ZoneResponse(1L, 1L, "Z-01", "Normál", ZoneType.NORMAL, true, NOW, NOW);
        when(zoneService.findAll(any(), any(), any(), any())).thenReturn(emptyPage());
        when(zoneService.findById(anyLong())).thenReturn(zone);
        when(zoneService.create(any())).thenReturn(zone);
        when(zoneService.update(anyLong(), any())).thenReturn(zone);
        when(zoneService.deactivate(anyLong())).thenReturn(zone);

        ShelfResponse shelf = new ShelfResponse(
                1L, 1L, "Z-01", "S-01", StorageType.RACK, 3,
                new BigDecimal("500.000"), new BigDecimal("2.000000"),
                BigDecimal.ZERO, BigDecimal.ZERO, true, NOW, NOW
        );
        when(shelfService.findAll(any(), any(), any(), any())).thenReturn(emptyPage());
        when(shelfService.findById(anyLong())).thenReturn(shelf);
        when(shelfService.findByCode(anyString())).thenReturn(shelf);
        when(shelfService.create(any())).thenReturn(shelf);
        when(shelfService.update(anyLong(), any())).thenReturn(shelf);
        when(shelfService.deactivate(anyLong())).thenReturn(shelf);

        ProductResponse product = new ProductResponse(
                1L, "SKU-1", "5991234567890", "Termék", "Leírás",
                BigDecimal.ONE, new BigDecimal("0.010000"), false, ZoneType.NORMAL, 5, true, NOW, NOW
        );
        when(productService.findAll(any(), any(), any(), any())).thenReturn(emptyPage());
        when(productService.findById(anyLong())).thenReturn(product);
        when(productService.findBySku(anyString())).thenReturn(product);
        when(productService.findByBarcode(anyString())).thenReturn(product);
        when(productService.create(any())).thenReturn(product);
        when(productService.update(anyLong(), any())).thenReturn(product);
        when(productService.deactivate(anyLong())).thenReturn(product);

        InboundResponse inbound = new InboundResponse(
                1L, 1L, "SKU-1", "Termék", 1L, "S-01", 0, "LOT-1",
                LocalDate.of(2027, 12, 31), 10, BigDecimal.TEN, BigDecimal.ONE, InventoryStatus.STORED, NOW
        );
        when(inventoryService.findAll(any(), any(), any(), any(), any())).thenReturn(emptyPage());
        when(inventoryService.receive(any(), anyLong())).thenReturn(inbound);
        when(inventoryService.transfer(any(), anyLong())).thenReturn(inbound);
        when(inventoryService.scrap(any(), anyLong())).thenReturn(inbound);
        when(shelfSuggestionService.suggest(anyLong(), anyInt(), any(), any())).thenReturn(List.of());

        DeliveryOrderResponse order = new DeliveryOrderResponse(
                1L, "DO-1", "Alfa Kft.", DeliveryOrderStatus.OPEN,
                LocalDate.of(2026, 12, 31), 1L, "admin", List.of(), NOW, NOW
        );
        when(deliveryOrderService.findAll(any(), any(), any())).thenReturn(emptyPage());
        when(deliveryOrderService.findById(anyLong())).thenReturn(order);
        when(deliveryOrderService.create(any(), anyLong())).thenReturn(order);
        when(deliveryOrderService.cancel(anyLong(), any(), anyLong())).thenReturn(order);

        TaskResponse task = new TaskResponse(
                1L, TaskType.PICKING, TaskStatus.PENDING, 1, 1L, "SKU-1", 1L,
                1L, "S-01", 0, null, null, null, 5, 1L, "DO-1",
                3L, "worker", 1L, "admin", null, List.of(), NOW, null, null, NOW
        );
        when(taskService.findAll(any(), any(), any(), any(), any())).thenReturn(emptyPage());
        when(taskService.findMyTasks(anyLong(), any(), any())).thenReturn(emptyPage());
        when(taskService.findById(anyLong())).thenReturn(task);
        when(taskService.create(any(), anyLong())).thenReturn(task);
        when(taskService.accept(anyLong(), anyLong())).thenReturn(task);
        when(taskService.complete(anyLong(), any(), anyLong(), any())).thenReturn(task);
        when(taskService.cancel(anyLong(), any(), anyLong(), any())).thenReturn(task);

        PageResponse<AuditLogResponse> emptyMovements = emptyPage();
        PageResponse<AuditEventResponse> emptyEvents = emptyPage();
        when(auditService.findMovements(any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(emptyMovements);
        when(auditService.findEvents(any(), any(), any(), any(), any(), any()))
                .thenReturn(emptyEvents);

        List<InventorySummaryItemDto> emptySummary = List.of();
        when(reportService.inventorySummary(any(), any(), any())).thenReturn(emptySummary);
        when(inventoryPdfExportService.exportInventorySummary(any()))
                .thenReturn("%PDF-1.4".getBytes(StandardCharsets.US_ASCII));
        when(inventoryPdfExportService.buildFilename(anyString())).thenReturn("inventory-report.pdf");
        when(reportService.movementHistory(any(), any(), any(), any(), any()))
                .thenReturn(new MovementHistoryReportResponse(null, null, 0, 0, Map.of(), emptyMovements));
    }

    @Test
    void enforcesRbacMatrixForMasterDataControllers() throws Exception {
        // Warehouses: GET -> ADMIN, DISPATCHER; write -> ADMIN only
        assertMatrix(HttpMethod.GET, "/api/v1/warehouses", null, 200, 200, 403);
        assertMatrix(HttpMethod.GET, "/api/v1/warehouses/1", null, 200, 200, 403);
        assertMatrix(HttpMethod.POST, "/api/v1/warehouses", WAREHOUSE_BODY, 201, 403, 403);
        assertMatrix(HttpMethod.PUT, "/api/v1/warehouses/1", WAREHOUSE_BODY, 200, 403, 403);
        assertMatrix(HttpMethod.PATCH, "/api/v1/warehouses/1/deactivate", null, 200, 403, 403);

        // Zones: GET -> ADMIN, DISPATCHER; write -> ADMIN only
        assertMatrix(HttpMethod.GET, "/api/v1/zones", null, 200, 200, 403);
        assertMatrix(HttpMethod.GET, "/api/v1/zones/1", null, 200, 200, 403);
        assertMatrix(HttpMethod.POST, "/api/v1/zones", ZONE_BODY, 201, 403, 403);
        assertMatrix(HttpMethod.PUT, "/api/v1/zones/1", ZONE_BODY, 200, 403, 403);
        assertMatrix(HttpMethod.PATCH, "/api/v1/zones/1/deactivate", null, 200, 403, 403);

        // Shelves: GET -> ALL; write -> ADMIN only
        assertMatrix(HttpMethod.GET, "/api/v1/shelves", null, 200, 200, 200);
        assertMatrix(HttpMethod.GET, "/api/v1/shelves/1", null, 200, 200, 200);
        assertMatrix(HttpMethod.GET, "/api/v1/shelves/code/S-01", null, 200, 200, 200);
        assertMatrix(HttpMethod.POST, "/api/v1/shelves", SHELF_BODY, 201, 403, 403);
        assertMatrix(HttpMethod.PUT, "/api/v1/shelves/1", SHELF_BODY, 200, 403, 403);
        assertMatrix(HttpMethod.PATCH, "/api/v1/shelves/1/deactivate", null, 200, 403, 403);

        // Products: GET -> ALL; write -> ADMIN only
        assertMatrix(HttpMethod.GET, "/api/v1/products", null, 200, 200, 200);
        assertMatrix(HttpMethod.GET, "/api/v1/products/1", null, 200, 200, 200);
        assertMatrix(HttpMethod.GET, "/api/v1/products/sku/SKU-1", null, 200, 200, 200);
        assertMatrix(HttpMethod.GET, "/api/v1/products/barcode/5991234567890", null, 200, 200, 200);
        assertMatrix(HttpMethod.POST, "/api/v1/products", PRODUCT_BODY, 201, 403, 403);
        assertMatrix(HttpMethod.PUT, "/api/v1/products/1", PRODUCT_BODY, 200, 403, 403);
        assertMatrix(HttpMethod.PATCH, "/api/v1/products/1/deactivate", null, 200, 403, 403);
    }

    @Test
    void enforcesRbacMatrixForInventoryDeliveryOrdersTasksAuditAndReports() throws Exception {
        // Inventory
        assertMatrix(HttpMethod.GET, "/api/v1/inventory", null, 200, 200, 200);
        assertMatrix(HttpMethod.GET, "/api/v1/inventory/suggest-shelf?productId=1&quantity=5", null, 200, 200, 200);
        assertMatrix(HttpMethod.POST, "/api/v1/inventory/inbound", INBOUND_BODY, 201, 201, 201);
        assertMatrix(HttpMethod.POST, "/api/v1/inventory/transfer", TRANSFER_BODY, 200, 200, 200);
        assertMatrix(HttpMethod.POST, "/api/v1/inventory/scrap", SCRAP_BODY, 200, 200, 403);

        // Delivery Orders
        assertMatrix(HttpMethod.GET, "/api/v1/delivery-orders", null, 200, 200, 403);
        assertMatrix(HttpMethod.GET, "/api/v1/delivery-orders/1", null, 200, 200, 200);
        assertMatrix(HttpMethod.POST, "/api/v1/delivery-orders", DO_BODY, 201, 201, 403);
        assertMatrix(HttpMethod.POST, "/api/v1/delivery-orders/1/cancel", CANCEL_BODY, 200, 200, 403);

        // Tasks
        assertMatrix(HttpMethod.GET, "/api/v1/tasks", null, 200, 200, 403);
        assertMatrix(HttpMethod.POST, "/api/v1/tasks", TASK_CREATE_BODY, 201, 201, 403);
        assertMatrix(HttpMethod.GET, "/api/v1/tasks/my-tasks", null, 200, 403, 200);
        assertMatrix(HttpMethod.GET, "/api/v1/tasks/1", null, 200, 200, 200);
        assertMatrix(HttpMethod.POST, "/api/v1/tasks/1/accept", null, 200, 403, 200);
        assertMatrix(HttpMethod.POST, "/api/v1/tasks/1/complete", TASK_COMPLETE_BODY, 200, 403, 200);
        assertMatrix(HttpMethod.POST, "/api/v1/tasks/1/cancel", CANCEL_BODY, 200, 200, 200);

        // Audit Log
        assertMatrix(HttpMethod.GET, "/api/v1/audit-log", null, 200, 200, 403);
        assertMatrix(HttpMethod.GET, "/api/v1/audit-log/events", null, 200, 200, 403);

        // Reports (including PDF export)
        assertMatrix(HttpMethod.GET, "/api/v1/reports/inventory-summary", null, 200, 200, 403);
        assertMatrix(HttpMethod.GET, "/api/v1/reports/inventory-pdf", null, 200, 200, 403);
        assertMatrix(HttpMethod.GET, "/api/v1/reports/movement-history", null, 200, 200, 403);
    }

    @Test
    void mapsMissingDatabaseActorTo401ProblemDetail() throws Exception {
        when(authenticatedUserProvider.requireCurrentActor())
                .thenThrow(new AuthenticationCredentialsNotFoundException("User missing"));

        mockMvc.perform(post("/api/v1/inventory/inbound")
                        .header(HttpHeaders.AUTHORIZATION, workerBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(INBOUND_BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/unauthorized"));
    }

    private void assertMatrix(
            HttpMethod method,
            String uri,
            String body,
            int adminStatus,
            int dispatcherStatus,
            int workerStatus
    ) throws Exception {
        // Anonymous -> always 401
        mockMvc.perform(buildRequest(method, uri, body, null))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/unauthorized"));

        assertRoleResponse(method, uri, body, adminBearer, adminStatus);
        assertRoleResponse(method, uri, body, dispatcherBearer, dispatcherStatus);
        assertRoleResponse(method, uri, body, workerBearer, workerStatus);
    }

    private void assertRoleResponse(
            HttpMethod method,
            String uri,
            String body,
            String bearer,
            int expectedStatus
    ) throws Exception {
        var resultActions = mockMvc.perform(buildRequest(method, uri, body, bearer))
                .andExpect(status().is(expectedStatus));
        if (expectedStatus == 403) {
            resultActions.andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/forbidden"));
        }
    }

    private MockHttpServletRequestBuilder buildRequest(
            HttpMethod method,
            String uri,
            String body,
            String bearer
    ) {
        MockHttpServletRequestBuilder builder = request(method, uri);
        if (bearer != null) {
            builder.header(HttpHeaders.AUTHORIZATION, bearer);
        }
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return builder;
    }

    private static <T> PageResponse<T> emptyPage() {
        return new PageResponse<>(List.of(), 0, 20, 0, 0, true, true);
    }
}

package hu.unideb.inf.backend.service.facade;

import hu.unideb.inf.backend.model.entity.InventoryItemEntity;
import hu.unideb.inf.backend.model.entity.LotEntity;
import hu.unideb.inf.backend.model.entity.ProductEntity;
import hu.unideb.inf.backend.model.entity.ShelfEntity;
import hu.unideb.inf.backend.model.entity.UserEntity;
import hu.unideb.inf.backend.model.entity.WarehouseEntity;
import hu.unideb.inf.backend.model.entity.ZoneEntity;
import hu.unideb.inf.backend.repository.InventoryItemRepository;
import hu.unideb.inf.backend.repository.ProductRepository;
import hu.unideb.inf.backend.repository.TaskRepository;
import hu.unideb.inf.backend.repository.UserRepository;
import hu.unideb.inf.backend.service.UserService;
import hu.unideb.inf.backend.service.audit.AuditService;
import hu.unideb.inf.backend.service.facade.dto.InventoryViewDto;
import hu.unideb.inf.backend.service.facade.dto.StockAlertDto;
import hu.unideb.inf.backend.service.facade.dto.WarehouseHierarchyDto;
import hu.unideb.inf.backend.service.facade.dto.ZoneLoadDto;
import hu.unideb.inf.backend.service.inventory.InventoryService;
import hu.unideb.inf.backend.service.masterdata.ProductService;
import hu.unideb.inf.backend.service.masterdata.ShelfService;
import hu.unideb.inf.backend.service.masterdata.WarehouseService;
import hu.unideb.inf.backend.service.masterdata.ZoneService;
import hu.unideb.inf.backend.service.report.ReportService;
import hu.unideb.inf.backend.service.suggestion.ShelfSuggestionService;
import hu.unideb.inf.core.dto.AuditLogResponse;
import hu.unideb.inf.core.dto.InboundRequest;
import hu.unideb.inf.core.dto.InboundResponse;
import hu.unideb.inf.core.dto.InventorySummaryItemDto;
import hu.unideb.inf.core.dto.PageResponse;
import hu.unideb.inf.core.dto.ProductRequest;
import hu.unideb.inf.core.dto.ProductResponse;
import hu.unideb.inf.core.dto.ScrapRequest;
import hu.unideb.inf.core.dto.ShelfRequest;
import hu.unideb.inf.core.dto.ShelfResponse;
import hu.unideb.inf.core.dto.ShelfSuggestionResponse;
import hu.unideb.inf.core.dto.UserCreateRequest;
import hu.unideb.inf.core.dto.UserResponse;
import hu.unideb.inf.core.dto.UserUpdateRequest;
import hu.unideb.inf.core.dto.WarehouseRequest;
import hu.unideb.inf.core.dto.WarehouseResponse;
import hu.unideb.inf.core.dto.ZoneRequest;
import hu.unideb.inf.core.dto.ZoneResponse;
import hu.unideb.inf.core.enums.InventoryStatus;
import hu.unideb.inf.core.enums.MovementType;
import hu.unideb.inf.core.enums.Role;
import hu.unideb.inf.core.enums.StorageType;
import hu.unideb.inf.core.enums.TaskStatus;
import hu.unideb.inf.core.enums.ZoneType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class LiveAdminViewFacadeTest {

    private static final Instant FIXED_INSTANT = Instant.parse("2026-11-15T10:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_INSTANT, ZoneOffset.UTC);
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 15);

    @Mock
    private ProductService productService;
    @Mock
    private WarehouseService warehouseService;
    @Mock
    private ZoneService zoneService;
    @Mock
    private ShelfService shelfService;
    @Mock
    private InventoryService inventoryService;
    @Mock
    private ShelfSuggestionService shelfSuggestionService;
    @Mock
    private AuditService auditService;
    @Mock
    private ReportService reportService;
    @Mock
    private UserService userService;
    @Mock
    private InventoryItemRepository inventoryItemRepository;
    @Mock
    private ProductRepository productRepository;
    @Mock
    private TaskRepository taskRepository;
    @Mock
    private UserRepository userRepository;

    private LiveAdminViewFacade facade;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        facade = new LiveAdminViewFacade(
                productService,
                warehouseService,
                zoneService,
                shelfService,
                inventoryService,
                shelfSuggestionService,
                auditService,
                reportService,
                userService,
                inventoryItemRepository,
                productRepository,
                taskRepository,
                userRepository,
                FIXED_CLOCK
        );
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Dashboard KPI counters should aggregate product, critical stock, and active task counts")
    void dashboardKpiCounters_shouldAggregateValues() {
        given(productRepository.countByActiveTrue()).willReturn(2L);
        given(reportService.inventorySummary(null, null, true)).willReturn(List.of(
                new InventorySummaryItemDto(1L, "SKU-1", "Termék 1", 2, 0, 2, 10, true)
        ));
        given(taskRepository.countByStatusIn(List.of(TaskStatus.PENDING, TaskStatus.IN_PROGRESS))).willReturn(3L);

        assertThat(facade.getTotalProducts()).isEqualTo(2);
        assertThat(facade.getCriticalStockCount()).isEqualTo(1);
        assertThat(facade.getActiveTasksCount()).isEqualTo(3);

        verify(productRepository).countByActiveTrue();
        verify(taskRepository).countByStatusIn(List.of(TaskStatus.PENDING, TaskStatus.IN_PROGRESS));
        verify(productService, never()).findAll(any(), any(), any(), any());
    }

    @Test
    @DisplayName("getOccupancyRate should handle normal, null-weight, and zero-maxWeight shelves")
    void getOccupancyRate_shouldHandleAllWeightEdgeCases() {
        ShelfResponse normal = shelfResponse(1L, 1L, "A-01", new BigDecimal("250"), new BigDecimal("500"), true);
        ShelfResponse nullWeights = shelfResponse(2L, 1L, "A-02", null, null, true);
        given(shelfService.findAll(null, null, true, Pageable.unpaged())).willReturn(pageOf(normal, nullWeights));

        assertThat(facade.getOccupancyRate()).isEqualTo("50%");

        ShelfResponse zeroMax = shelfResponse(3L, 1L, "A-03", new BigDecimal("10"), BigDecimal.ZERO, true);
        given(shelfService.findAll(null, null, true, Pageable.unpaged())).willReturn(pageOf(zeroMax));

        assertThat(facade.getOccupancyRate()).isEqualTo("0%");

        given(shelfService.findAll(null, null, true, Pageable.unpaged())).willReturn(pageOf());
        assertThat(facade.getOccupancyRate()).isEqualTo("0%");
    }

    @Test
    @DisplayName("getZoneLoads should classify <70%, 70-90%, >90% critical, and null-weight zones")
    void getZoneLoads_shouldClassifyAllUtilizationBands() {
        ZoneResponse zLow = zoneResponse(1L, 1L, "Z-A", "Alacsony Zóna", ZoneType.NORMAL, true);
        ZoneResponse zMid = zoneResponse(2L, 1L, "Z-B", "Közepes Zóna", ZoneType.CHILLED, true);
        ZoneResponse zCrit = zoneResponse(3L, 1L, "Z-C", "Kritikus Zóna", ZoneType.HAZARDOUS, true);
        ZoneResponse zEmpty = zoneResponse(4L, 1L, "Z-D", "Üres Zóna", ZoneType.NORMAL, true);

        ShelfResponse sLow = shelfResponse(1L, 1L, "A-01", new BigDecimal("50"), new BigDecimal("100"), true);
        ShelfResponse sNull = shelfResponse(2L, 1L, "A-02", null, null, true);
        ShelfResponse sMid = shelfResponse(3L, 2L, "B-01", new BigDecimal("80"), new BigDecimal("100"), true);
        ShelfResponse sCrit = shelfResponse(4L, 3L, "C-01", new BigDecimal("95"), new BigDecimal("100"), true);

        given(zoneService.findAll(null, null, true, Pageable.unpaged())).willReturn(pageOf(zLow, zMid, zCrit, zEmpty));
        given(shelfService.findAll(null, null, true, Pageable.unpaged())).willReturn(pageOf(sLow, sNull, sMid, sCrit));

        List<ZoneLoadDto> loads = facade.getZoneLoads();

        assertThat(loads).hasSize(4);
        assertThat(loads.get(0)).satisfies(z -> {
            assertThat(z.name()).isEqualTo("Alacsony Zóna (Z-A)");
            assertThat(z.percentage()).isEqualTo(50);
            assertThat(z.critical()).isFalse();
            assertThat(z.progressBarClass()).isEqualTo("bg-success");
            assertThat(z.detailsTextClass()).isEqualTo("text-muted");
        });
        assertThat(loads.get(1)).satisfies(z -> {
            assertThat(z.percentage()).isEqualTo(80);
            assertThat(z.critical()).isFalse();
            assertThat(z.progressBarClass()).isEqualTo("bg-primary");
            assertThat(z.detailsTextClass()).isEqualTo("text-muted");
        });
        assertThat(loads.get(2)).satisfies(z -> {
            assertThat(z.percentage()).isEqualTo(95);
            assertThat(z.critical()).isTrue();
            assertThat(z.progressBarClass()).isEqualTo("bg-danger");
            assertThat(z.detailsTextClass()).isEqualTo("text-danger fw-bold");
        });
        assertThat(loads.get(3)).satisfies(z -> {
            assertThat(z.percentage()).isZero();
            assertThat(z.critical()).isFalse();
            assertThat(z.progressBarClass()).isEqualTo("bg-success");
        });
    }

    @Test
    @DisplayName("getStockAlerts should include low stock, expired, expiring soon, and skip fully reserved or healthy items")
    void getStockAlerts_shouldCoverAllAlertBranches() {
        given(reportService.inventorySummary(null, null, true)).willReturn(List.of(
                new InventorySummaryItemDto(1L, "SKU-LOW", "Kevés Termék", 3, 0, 3, 10, true)
        ));

        InventoryItemEntity expired = inventoryItem(
                1L, "SKU-EXP", "Lejárt Termék", ZoneType.HAZARDOUS, 1L, "C-01", "Z-C",
                "LOT-EXP", TODAY.minusDays(2), 10, 0, InventoryStatus.STORED, FIXED_INSTANT.plusSeconds(10)
        );
        InventoryItemEntity expiringSoon = inventoryItem(
                2L, "SKU-SOON", "Hamarosan Lejáró", ZoneType.CHILLED, 2L, "B-01", "Z-B",
                "LOT-SOON", TODAY.plusDays(5), 10, 2, InventoryStatus.STORED, FIXED_INSTANT
        );
        InventoryItemEntity healthy = inventoryItem(
                3L, "SKU-OK", "Érvényes Termék", ZoneType.NORMAL, 3L, "A-01", "Z-A",
                "LOT-OK", TODAY.plusDays(90), 20, 0, InventoryStatus.STORED, FIXED_INSTANT
        );
        InventoryItemEntity fullyReservedExpired = inventoryItem(
                4L, "SKU-RES", "Lefoglalt Lejárt", ZoneType.NORMAL, 3L, "A-01", "Z-A",
                "LOT-RES", TODAY.minusDays(1), 10, 10, InventoryStatus.STORED, FIXED_INSTANT
        );
        given(inventoryItemRepository.findAllWithDetails())
                .willReturn(List.of(expired, expiringSoon, healthy, fullyReservedExpired));

        List<StockAlertDto> alerts = facade.getStockAlerts();

        assertThat(alerts).hasSize(3);
        assertThat(alerts.get(0).title()).isEqualTo("Kevés Termék (SKU-LOW)");
        assertThat(alerts.get(0).actionLabel()).isEqualTo("Bevételezés");
        assertThat(alerts.get(1).title()).isEqualTo("Lejárt Termék (LOT-EXP)");
        assertThat(alerts.get(1).badgeSeverity()).isEqualTo("danger");
        assertThat(alerts.get(1).actionLabel()).isEqualTo("Selejtezés");
        assertThat(alerts.get(2).title()).isEqualTo("Hamarosan Lejáró (LOT-SOON)");
        assertThat(alerts.get(2).badgeSeverity()).isEqualTo("warning");
        assertThat(alerts.get(2).badgeText()).contains("5 napon belül");

        List<InventoryViewDto> expiredOnly = facade.getExpiredInventoryItems();
        assertThat(expiredOnly).extracting(InventoryViewDto::batchNumber).containsExactly("LOT-EXP");
    }

    @Test
    @DisplayName("getInventoryItems should use fetch-join methods and filter by quantity, status, zoneType, and query")
    void getInventoryItems_shouldUseFetchJoinsAndFilterCorrectly() {
        InventoryItemEntity validNormal = inventoryItem(
                10L, "SKU-100", "Motorolaj 5W30", ZoneType.NORMAL, 1L, "A-01-1", "Z-A",
                "LOT-ALPHA", TODAY.plusDays(60), 15, 0, InventoryStatus.STORED, FIXED_INSTANT.minusSeconds(10)
        );
        InventoryItemEntity validChilled = inventoryItem(
                11L, "SKU-200", "Hűtőfolyadék", ZoneType.CHILLED, 2L, "B-01-1", "Z-B",
                "LOT-BETA", TODAY.plusDays(60), 10, 0, InventoryStatus.STORED, FIXED_INSTANT
        );
        InventoryItemEntity zeroQty = inventoryItem(
                12L, "SKU-ZERO", "Üres", ZoneType.NORMAL, 1L, "A-01-1", "Z-A",
                "LOT-ZERO", null, 0, 0, InventoryStatus.STORED, FIXED_INSTANT
        );
        InventoryItemEntity depleted = inventoryItem(
                13L, "SKU-DEP", "Kimerült", ZoneType.NORMAL, 1L, "A-01-1", "Z-A",
                "LOT-DEP", null, 5, 0, InventoryStatus.DEPLETED, FIXED_INSTANT
        );
        InventoryItemEntity nullFields = inventoryItem(
                14L, null, null, ZoneType.NORMAL, 1L, null, "Z-A",
                null, null, 3, 0, InventoryStatus.STORED, null
        );

        given(inventoryItemRepository.findAllWithDetails())
                .willReturn(List.of(validNormal, validChilled, zeroQty, depleted, nullFields));
        given(inventoryItemRepository.findByShelfIdWithDetails(1L))
                .willReturn(List.of(validNormal, nullFields));

        // Blank query + no filters returns all non-zero non-depleted sorted by receivedAt desc (nulls last)
        List<InventoryViewDto> all = facade.getInventoryItems("   ", null, null);
        assertThat(all).extracting(InventoryViewDto::id).containsExactly(11L, 10L, 14L);
        verify(inventoryItemRepository).findAllWithDetails();

        // Filter by shelfId calls findByShelfIdWithDetails
        assertThat(facade.getInventoryItems(null, 1L, ZoneType.NORMAL))
                .extracting(InventoryViewDto::id)
                .containsExactly(10L, 14L);
        verify(inventoryItemRepository).findByShelfIdWithDetails(1L);

        // Query matches SKU, productName, batchNumber, shelfCode, and rejects null-field item
        assertThat(facade.getInventoryItems("sku-100", null, null)).extracting(InventoryViewDto::id).containsExactly(10L);
        assertThat(facade.getInventoryItems("motorolaj", null, null)).extracting(InventoryViewDto::id).containsExactly(10L);
        assertThat(facade.getInventoryItems("lot-alpha", null, null)).extracting(InventoryViewDto::id).containsExactly(10L);
        assertThat(facade.getInventoryItems("a-01-1", null, null)).extracting(InventoryViewDto::id).containsExactly(10L);
        assertThat(facade.getInventoryItems("not-found", null, null)).isEmpty();
    }

    @Test
    @DisplayName("getCurrentUsername and getCurrentUserRole should resolve DB users, SecurityContext fallbacks, and unauthenticated contexts")
    void currentUserResolution_shouldCoverAllAuthBranches() {
        // Null authentication
        SecurityContextHolder.clearContext();
        assertThat(facade.getCurrentUsername()).isEqualTo("Vendég");
        assertThat(facade.getCurrentUserRole()).isEqualTo("Felhasználó");

        // Unauthenticated Authentication object
        Authentication unauth = mock(Authentication.class);
        given(unauth.isAuthenticated()).willReturn(false);
        SecurityContextHolder.getContext().setAuthentication(unauth);
        assertThat(facade.getCurrentUsername()).isEqualTo("Vendég");
        assertThat(facade.getCurrentUserRole()).isEqualTo("Felhasználó");

        // Anonymous user
        authenticate("anonymousUser", "ROLE_ANONYMOUS");
        assertThat(facade.getCurrentUsername()).isEqualTo("Vendég");
        assertThat(facade.getCurrentUserRole()).isEqualTo("Felhasználó");

        // Blank username & null username
        authenticate("   ", "ROLE_ADMIN");
        assertThat(facade.getCurrentUsername()).isEqualTo("Vendég");
        Authentication nullNameAuth = mock(Authentication.class);
        given(nullNameAuth.isAuthenticated()).willReturn(true);
        given(nullNameAuth.getName()).willReturn(null);
        given(nullNameAuth.getAuthorities()).willReturn(null);
        SecurityContextHolder.getContext().setAuthentication(nullNameAuth);
        assertThat(facade.getCurrentUsername()).isEqualTo("Vendég");
        assertThat(facade.getCurrentUserRole()).isEqualTo("Felhasználó");

        // DB users for all 3 roles
        UserEntity adminEntity = userEntity(1L, "db_admin", "Nagy Admin", Role.ADMIN);
        UserEntity dispatcherEntity = userEntity(2L, "db_disp", "Kiss Diszpécser", Role.DISPATCHER);
        UserEntity workerEntity = userEntity(3L, "db_work", "Szabó Raktáros", Role.WORKER);
        given(userRepository.findByUsername("db_admin")).willReturn(Optional.of(adminEntity));
        given(userRepository.findByUsername("db_disp")).willReturn(Optional.of(dispatcherEntity));
        given(userRepository.findByUsername("db_work")).willReturn(Optional.of(workerEntity));

        authenticate("db_admin", "ROLE_ADMIN");
        assertThat(facade.getCurrentUsername()).isEqualTo("Nagy Admin");
        assertThat(facade.getCurrentUserRole()).isEqualTo("Adminisztrátor");

        authenticate("db_disp", "ROLE_DISPATCHER");
        assertThat(facade.getCurrentUsername()).isEqualTo("Kiss Diszpécser");
        assertThat(facade.getCurrentUserRole()).isEqualTo("Diszpécser");

        authenticate("db_work", "ROLE_WORKER");
        assertThat(facade.getCurrentUsername()).isEqualTo("Szabó Raktáros");
        assertThat(facade.getCurrentUserRole()).isEqualTo("Raktáros");

        // Non-DB user with Spring Security authorities
        given(userRepository.findByUsername("ext_user")).willReturn(Optional.empty());
        authenticate("ext_user", "ROLE_ADMIN");
        assertThat(facade.getCurrentUsername()).isEqualTo("ext_user");
        assertThat(facade.getCurrentUserRole()).isEqualTo("Adminisztrátor");

        authenticate("ext_user", "ROLE_DISPATCHER");
        assertThat(facade.getCurrentUserRole()).isEqualTo("Diszpécser");

        authenticate("ext_user", "ROLE_WORKER");
        assertThat(facade.getCurrentUserRole()).isEqualTo("Raktáros");

        authenticate("ext_user", "ROLE_CUSTOM");
        assertThat(facade.getCurrentUserRole()).isEqualTo("Felhasználó");
    }

    @Test
    @DisplayName("registerInbound and scrapInventory should require an authenticated DB user and handle scrap audit lookup fallback")
    void inboundAndScrap_shouldEnforceActorAndHandleAuditFallback() {
        InboundRequest inboundReq = new InboundRequest(1L, 1L, 0, "LOT-1", TODAY.plusDays(30), 5);
        ScrapRequest scrapReq = new ScrapRequest(10L, 3, "Sérült csomagolás");

        // Unauthenticated -> AuthenticationCredentialsNotFoundException
        SecurityContextHolder.clearContext();
        assertThatThrownBy(() -> facade.registerInbound(inboundReq))
                .isInstanceOf(AuthenticationCredentialsNotFoundException.class)
                .hasMessage("Hitelesített felhasználó szükséges a művelethez.");
        assertThatThrownBy(() -> facade.scrapInventory(scrapReq))
                .isInstanceOf(AuthenticationCredentialsNotFoundException.class)
                .hasMessage("Hitelesített felhasználó szükséges a művelethez.");

        // Authenticated but missing in DB -> AuthenticationCredentialsNotFoundException
        authenticate("ghost", "ROLE_ADMIN");
        given(userRepository.findByUsername("ghost")).willReturn(Optional.empty());
        assertThatThrownBy(() -> facade.registerInbound(inboundReq))
                .isInstanceOf(AuthenticationCredentialsNotFoundException.class);
        verify(inventoryService, never()).receive(any(), any());
        verify(inventoryService, never()).scrap(any(), any());

        // Authenticated DB user
        UserEntity actor = userEntity(7L, "admin", "Rendszer Admin", Role.ADMIN);
        authenticate("admin", "ROLE_ADMIN");
        given(userRepository.findByUsername("admin")).willReturn(Optional.of(actor));

        InboundResponse inboundResp = new InboundResponse(
                10L, 1L, "SKU-1", "Termék 1", 2L, "A-01", 0, "LOT-1",
                TODAY.plusDays(30), 5, new BigDecimal("10"), new BigDecimal("0.5"),
                InventoryStatus.STORED, FIXED_INSTANT
        );
        given(inventoryService.receive(inboundReq, 7L)).willReturn(inboundResp);
        assertThat(facade.registerInbound(inboundReq)).isEqualTo(inboundResp);

        // scrapInventory when auditService returns a recorded log entry
        AuditLogResponse recordedLog = new AuditLogResponse(
                99L, MovementType.SCRAP, 1L, "SKU-1", "Termék 1", 10L, 2L, "A-01", 0,
                null, null, null, 3, "Sérült csomagolás", null, 7L, "admin", FIXED_INSTANT
        );
        given(inventoryService.scrap(scrapReq, 7L)).willReturn(inboundResp);
        given(auditService.findMovements(
                MovementType.SCRAP, 1L, null, 2L, null, null, null, null, PageRequest.of(0, 1)
        )).willReturn(pageOf(recordedLog));

        assertThat(facade.scrapInventory(scrapReq)).isEqualTo(recordedLog);

        // scrapInventory fallback when auditService returns empty list
        given(auditService.findMovements(
                MovementType.SCRAP, 1L, null, 2L, null, null, null, null, PageRequest.of(0, 1)
        )).willReturn(pageOf());

        AuditLogResponse fallback = facade.scrapInventory(scrapReq);
        assertThat(fallback.id()).isNull();
        assertThat(fallback.movementType()).isEqualTo(MovementType.SCRAP);
        assertThat(fallback.productSku()).isEqualTo("SKU-1");
        assertThat(fallback.quantity()).isEqualTo(3);
        assertThat(fallback.reason()).isEqualTo("Sérült csomagolás");
        assertThat(fallback.performedById()).isEqualTo(7L);
        assertThat(fallback.performedByUsername()).isEqualTo("admin");
        assertThat(fallback.createdAt()).isEqualTo(FIXED_INSTANT);
    }

    @Test
    @DisplayName("getAuditLogs and getScrapHistory should filter by date bounds and SKU including null SKU handling")
    void auditLogsAndScrapHistory_shouldFilterProperly() {
        AuditLogResponse matching = new AuditLogResponse(
                1L, MovementType.INBOUND, 1L, "SKU-1092", "Fékfolyadék", 10L, null, null, null,
                2L, "A-01", 0, 5, "Bevét", null, 1L, "admin", FIXED_INSTANT
        );
        AuditLogResponse otherSku = new AuditLogResponse(
                2L, MovementType.INBOUND, 2L, "SKU-9999", "Másik", 11L, null, null, null,
                2L, "A-01", 0, 5, "Bevét", null, 1L, "admin", FIXED_INSTANT
        );
        AuditLogResponse nullSku = new AuditLogResponse(
                3L, MovementType.SCRAP, 3L, null, "Ismeretlen", 12L, 2L, "A-01", 0,
                null, null, null, 1, "Selejt", null, 1L, "admin", FIXED_INSTANT
        );

        given(auditService.findMovements(
                eq(MovementType.INBOUND), isNull(), isNull(), isNull(), isNull(), isNull(),
                any(Instant.class), any(Instant.class), eq(Pageable.unpaged())
        )).willReturn(pageOf(matching, otherSku, nullSku));

        List<AuditLogResponse> filtered = facade.getAuditLogs(
                MovementType.INBOUND, "  sku-1092 ", TODAY.minusDays(1), TODAY
        );
        assertThat(filtered).containsExactly(matching);

        given(auditService.findMovements(
                isNull(), isNull(), isNull(), isNull(), isNull(), isNull(),
                isNull(), isNull(), eq(Pageable.unpaged())
        )).willReturn(pageOf(matching, nullSku));

        assertThat(facade.getAuditLogs(null, null, null, null)).containsExactly(matching, nullSku);

        given(auditService.findMovements(
                eq(MovementType.SCRAP), isNull(), isNull(), isNull(), isNull(), isNull(),
                isNull(), isNull(), eq(Pageable.unpaged())
        )).willReturn(pageOf(nullSku));
        assertThat(facade.getScrapHistory()).containsExactly(nullSku);
    }

    @Test
    @DisplayName("Masterdata, suggestion, and user operations should delegate and toggle active flags properly")
    void masterdataSuggestionsAndUsers_shouldDelegateAndToggle() {
        // Products
        ProductResponse product = productResponse(1L, "SKU-1", ZoneType.NORMAL);
        ProductRequest prodReq = new ProductRequest(
                "SKU-1", "123", "Név", "Leírás", BigDecimal.ONE, BigDecimal.ONE, false, ZoneType.NORMAL, 5, true
        );
        given(productService.findAll("q", ZoneType.NORMAL, null, Pageable.unpaged())).willReturn(pageOf(product));
        given(productService.findById(1L)).willReturn(product);
        given(productService.create(prodReq)).willReturn(product);
        given(productService.update(1L, prodReq)).willReturn(product);

        assertThat(facade.getProducts("q", ZoneType.NORMAL)).containsExactly(product);
        assertThat(facade.getProductById(1L)).isEqualTo(product);
        assertThat(facade.createProduct(prodReq)).isEqualTo(product);
        assertThat(facade.updateProduct(1L, prodReq)).isEqualTo(product);

        // Suggest shelves
        assertThat(facade.suggestShelves(null, 5)).isEmpty();
        assertThat(facade.suggestShelves(1L, 0)).isEmpty();
        ShelfSuggestionResponse suggestion = new ShelfSuggestionResponse(
                1L, "A-01", ZoneType.NORMAL, BigDecimal.TEN, BigDecimal.ONE
        );
        given(shelfSuggestionService.suggest(1L, 5, null, null)).willReturn(List.of(suggestion));
        assertThat(facade.suggestShelves(1L, 5)).containsExactly(suggestion);

        // Warehouses, Zones, Shelves + hierarchy + toggles
        WarehouseResponse activeWh = new WarehouseResponse(1L, "WH-1", "Raktár", "Cím", true, FIXED_INSTANT, FIXED_INSTANT);
        WarehouseResponse inactiveWh = new WarehouseResponse(1L, "WH-1", "Raktár", "Cím", false, FIXED_INSTANT, FIXED_INSTANT);
        WarehouseRequest whReq = new WarehouseRequest("WH-1", "Raktár", "Cím", true);
        given(warehouseService.findAll(null, Pageable.unpaged())).willReturn(pageOf(activeWh));
        given(warehouseService.findById(1L)).willReturn(activeWh, inactiveWh);
        given(warehouseService.create(whReq)).willReturn(activeWh);
        given(warehouseService.update(eq(1L), any(WarehouseRequest.class))).willReturn(activeWh);
        given(warehouseService.deactivate(1L)).willReturn(inactiveWh);

        ZoneResponse activeZone = zoneResponse(10L, 1L, "Z-1", "Zóna 1", ZoneType.NORMAL, true);
        ZoneResponse inactiveZone = zoneResponse(10L, 1L, "Z-1", "Zóna 1", ZoneType.NORMAL, false);
        ZoneRequest zoneReq = new ZoneRequest(1L, "Z-1", "Zóna 1", ZoneType.NORMAL, true);
        given(zoneService.findAll(null, null, null, Pageable.unpaged())).willReturn(pageOf(activeZone));
        given(zoneService.findById(10L)).willReturn(activeZone, inactiveZone);
        given(zoneService.create(zoneReq)).willReturn(activeZone);
        given(zoneService.update(eq(10L), any(ZoneRequest.class))).willReturn(activeZone);
        given(zoneService.deactivate(10L)).willReturn(inactiveZone);

        ShelfResponse activeShelf = shelfResponse(100L, 10L, "A-01", BigDecimal.TEN, new BigDecimal("100"), true);
        ShelfResponse inactiveShelf = shelfResponse(100L, 10L, "A-01", BigDecimal.TEN, new BigDecimal("100"), false);
        ShelfRequest shelfReq = new ShelfRequest(
                10L, "A-01", StorageType.RACK, 3, new BigDecimal("100"), BigDecimal.ONE, true
        );
        given(shelfService.findAll(null, null, null, Pageable.unpaged())).willReturn(pageOf(activeShelf));
        given(shelfService.findById(100L)).willReturn(activeShelf, inactiveShelf);
        given(shelfService.create(shelfReq)).willReturn(activeShelf);
        given(shelfService.update(eq(100L), any(ShelfRequest.class))).willReturn(activeShelf);
        given(shelfService.deactivate(100L)).willReturn(inactiveShelf);

        List<WarehouseHierarchyDto> hierarchy = facade.getWarehouseHierarchy();
        assertThat(hierarchy).hasSize(1);
        assertThat(hierarchy.get(0).zones()).hasSize(1);
        assertThat(hierarchy.get(0).zones().get(0).shelves()).hasSize(1);

        assertThat(facade.createWarehouse(whReq)).isEqualTo(activeWh);
        assertThat(facade.updateWarehouse(1L, whReq)).isEqualTo(activeWh);
        assertThat(facade.toggleWarehouseActive(1L).active()).isFalse();
        assertThat(facade.toggleWarehouseActive(1L).active()).isTrue();
        assertThat(facade.getWarehouseById(1L)).isNotNull();

        assertThat(facade.createZone(zoneReq)).isEqualTo(activeZone);
        assertThat(facade.updateZone(10L, zoneReq)).isEqualTo(activeZone);
        assertThat(facade.toggleZoneActive(10L).active()).isFalse();
        assertThat(facade.toggleZoneActive(10L).active()).isTrue();
        assertThat(facade.getZoneById(10L)).isNotNull();

        assertThat(facade.createShelf(shelfReq)).isEqualTo(activeShelf);
        assertThat(facade.updateShelf(100L, shelfReq)).isEqualTo(activeShelf);
        assertThat(facade.toggleShelfActive(100L).active()).isFalse();
        assertThat(facade.toggleShelfActive(100L).active()).isTrue();
        assertThat(facade.getShelfById(100L)).isNotNull();

        // Users
        UserResponse activeUser = new UserResponse(5L, "u1", "Teszt User", Role.WORKER, true, FIXED_INSTANT, FIXED_INSTANT);
        UserResponse inactiveUser = new UserResponse(5L, "u1", "Teszt User", Role.WORKER, false, FIXED_INSTANT, FIXED_INSTANT);
        UserCreateRequest createUserReq = new UserCreateRequest("u1", "Secret123!", "Teszt User", Role.WORKER, true);
        given(userService.getUsers(null, null, Pageable.unpaged())).willReturn(pageOf(activeUser));
        given(userService.createUser(createUserReq)).willReturn(activeUser);
        given(userService.getUserById(5L)).willReturn(activeUser);
        given(userService.updateUser(eq(5L), any(UserUpdateRequest.class))).willReturn(inactiveUser);

        assertThat(facade.getUsers()).containsExactly(activeUser);
        assertThat(facade.createUser(createUserReq)).isEqualTo(activeUser);
        assertThat(facade.toggleUserActive(5L).active()).isFalse();
    }

    private void authenticate(String username, String authority) {
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                username,
                "N/A",
                List.of(new SimpleGrantedAuthority(authority))
        );
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @SafeVarargs
    private static <T> PageResponse<T> pageOf(T... items) {
        List<T> list = List.of(items);
        return new PageResponse<>(list, 0, list.size(), list.size(), 1, true, true);
    }

    private static ProductResponse productResponse(Long id, String sku, ZoneType zoneType) {
        return new ProductResponse(
                id, sku, "BAR-" + id, "Termék " + id, "Leírás",
                BigDecimal.ONE, BigDecimal.ONE, false, zoneType, 5, true, FIXED_INSTANT, FIXED_INSTANT
        );
    }

    private static ZoneResponse zoneResponse(Long id, Long whId, String code, String name, ZoneType type, boolean active) {
        return new ZoneResponse(id, whId, code, name, type, active, FIXED_INSTANT, FIXED_INSTANT);
    }

    private static ShelfResponse shelfResponse(
            Long id, Long zoneId, String code, BigDecimal currentWeight, BigDecimal maxWeight, boolean active
    ) {
        return new ShelfResponse(
                id, zoneId, "Z-" + zoneId, code, StorageType.RACK, 3,
                maxWeight, new BigDecimal("5.0"), currentWeight, BigDecimal.ONE,
                active, FIXED_INSTANT, FIXED_INSTANT
        );
    }

    private static UserEntity userEntity(Long id, String username, String fullName, Role role) {
        UserEntity entity = new UserEntity(username, "hash", fullName, role, true);
        entity.setId(id);
        return entity;
    }

    private static InventoryItemEntity inventoryItem(
            Long id,
            String sku,
            String productName,
            ZoneType zoneType,
            Long shelfId,
            String shelfCode,
            String zoneCode,
            String lotNumber,
            LocalDate expirationDate,
            int quantity,
            int reservedQuantity,
            InventoryStatus status,
            Instant receivedAt
    ) {
        WarehouseEntity warehouse = new WarehouseEntity("WH-1", "Raktár", "Cím", true);
        ZoneEntity zone = new ZoneEntity(warehouse, zoneCode, "Zóna", zoneType, true);
        ShelfEntity shelf = new ShelfEntity(zone, shelfCode, StorageType.RACK, 3, BigDecimal.TEN, BigDecimal.ONE, true);
        shelf.setId(shelfId);

        ProductEntity product = new ProductEntity(
                sku, "BAR", productName, "Desc", BigDecimal.ONE, BigDecimal.ONE, zoneType, 5, true
        );
        product.setId(id);

        LotEntity lot = new LotEntity(product, lotNumber, expirationDate);
        InventoryItemEntity item = new InventoryItemEntity();
        item.setId(id);
        item.setShelf(shelf);
        item.setLot(lot);
        item.setTierLevel(1);
        item.setQuantity(quantity);
        item.setReservedQuantity(reservedQuantity);
        item.setStatus(status);
        item.setReceivedAt(receivedAt);
        return item;
    }
}

package hu.unideb.inf.backend.controller.web;

import hu.unideb.inf.backend.config.ClockConfig;
import hu.unideb.inf.backend.service.facade.AdminViewFacade;
import hu.unideb.inf.backend.service.facade.dto.InventoryViewDto;
import hu.unideb.inf.core.dto.InboundRequest;
import hu.unideb.inf.core.dto.InboundResponse;
import hu.unideb.inf.core.dto.ProductResponse;
import hu.unideb.inf.core.dto.ShelfResponse;
import hu.unideb.inf.core.dto.ShelfSuggestionResponse;
import hu.unideb.inf.core.enums.InventoryStatus;
import hu.unideb.inf.core.enums.StorageType;
import hu.unideb.inf.core.enums.ZoneType;
import hu.unideb.inf.core.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(AdminInventoryController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(ClockConfig.class)
class AdminInventoryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AdminViewFacade adminViewFacade;

    private InventoryViewDto expiredItem;
    private InventoryViewDto soonExpiringItem;
    private InventoryViewDto validItem;
    private ProductResponse product;
    private ShelfResponse shelf;
    private ShelfSuggestionResponse suggestion;

    @BeforeEach
    void setUp() {
        Instant now = Instant.parse("2026-10-01T10:00:00Z");
        LocalDate today = LocalDate.now();

        expiredItem = new InventoryViewDto(
                1L, 1L, "SKU-1092", "Fékfolyadék DOT4 500ml", ZoneType.HAZARDOUS,
                5L, "C-01-1", "Z-HAZ-C", 0, "LOT-DOT4-2026-01",
                today.minusDays(5), 15, 0, InventoryStatus.STORED, now
        );
        soonExpiringItem = new InventoryViewDto(
                2L, 2L, "SKU-2044", "Szintetikus Motorolaj 5W30 4L", ZoneType.NORMAL,
                2L, "A-02-1", "Z-NORM-A", 1, "LOT-44",
                today.plusDays(7), 40, 10, InventoryStatus.STORED, now
        );
        validItem = new InventoryViewDto(
                3L, 3L, "SKU-3011", "Hűtőfolyadék Koncentrátum", ZoneType.CHILLED,
                3L, "B-01-1", "Z-CHILL-B", 2, "LOT-COOL-2027",
                today.plusDays(120), 20, 0, InventoryStatus.STORED, now
        );

        product = new ProductResponse(
                2L, "SKU-2044", "5901234567891", "Szintetikus Motorolaj 5W30 4L", "Motorolaj",
                new BigDecimal("3.800"), new BigDecimal("0.004500"), false, ZoneType.NORMAL,
                20, true, now, now
        );
        shelf = new ShelfResponse(
                1L, 1L, "Z-NORM-A", "A-01-1", StorageType.RACK, 4,
                new BigDecimal("1000.000"), new BigDecimal("3.000000"),
                new BigDecimal("450.000"), new BigDecimal("1.200000"),
                true, now, now
        );
        suggestion = new ShelfSuggestionResponse(
                1L, "A-01-1", ZoneType.NORMAL,
                new BigDecimal("550.000"), new BigDecimal("1.800000")
        );

        given(adminViewFacade.getCurrentUsername()).willReturn("Adminisztrátor");
        given(adminViewFacade.getCurrentUserRole()).willReturn("Diszpécser");
        given(adminViewFacade.getInventoryItems(null, null, null))
                .willReturn(List.of(expiredItem, soonExpiringItem, validItem));
        given(adminViewFacade.getShelves()).willReturn(List.of(shelf));
        given(adminViewFacade.getProducts(null, null)).willReturn(List.of(product));
    }

    @Test
    @DisplayName("GET /admin/inventory should return 200 OK and render inventory table with batch, tier and expiry")
    void listInventory_shouldReturn200AndRenderItems() throws Exception {
        mockMvc.perform(get("/admin/inventory"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/inventory/list"))
                .andExpect(model().attribute("activeMenu", "inventory"))
                .andExpect(model().attribute("totalQuantity", 75))
                .andExpect(model().attribute("totalReserved", 10))
                .andExpect(model().attribute("expiredCount", 1L))
                .andExpect(model().attribute("expiringSoonCount", 1L))
                .andExpect(content().string(containsString("LOT-DOT4-2026-01")))
                .andExpect(content().string(containsString("LOT-44")))
                .andExpect(content().string(containsString("Szint 0")))
                .andExpect(content().string(containsString("Szint 1")))
                .andExpect(content().string(containsString("Lejárt")))
                .andExpect(content().string(containsString("Hamarosan lejár")))
                .andExpect(content().string(containsString("Érvényes")));
    }

    @Test
    @DisplayName("GET /admin/inventory with filters should forward query, shelfId and zoneType to facade")
    void listInventory_withFilters_shouldForwardParameters() throws Exception {
        given(adminViewFacade.getInventoryItems("LOT-44", 2L, ZoneType.NORMAL))
                .willReturn(List.of(soonExpiringItem));

        mockMvc.perform(get("/admin/inventory")
                        .param("query", "LOT-44")
                        .param("shelfId", "2")
                        .param("zoneType", "NORMAL"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/inventory/list"))
                .andExpect(model().attribute("query", "LOT-44"))
                .andExpect(model().attribute("selectedShelfId", 2L))
                .andExpect(model().attribute("selectedZoneType", ZoneType.NORMAL))
                .andExpect(content().string(containsString("LOT-44")));

        verify(adminViewFacade).getInventoryItems("LOT-44", 2L, ZoneType.NORMAL);
    }

    @Test
    @DisplayName("GET /admin/inventory/new without params should render empty inbound form")
    void showInboundForm_withoutParams_shouldReturn200() throws Exception {
        mockMvc.perform(get("/admin/inventory/new"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/inventory/inbound-form"))
                .andExpect(model().attribute("activeMenu", "inventory"))
                .andExpect(model().attributeExists("inboundRequest", "products", "shelves"))
                .andExpect(model().attribute("suggestionRequested", false));

        verify(adminViewFacade, never()).suggestShelves(any(), eq(1));
    }

    @Test
    @DisplayName("GET /admin/inventory/new with productId and quantity should show best-fit shelf suggestions")
    void showInboundForm_withProductAndQuantity_shouldSuggestShelves() throws Exception {
        given(adminViewFacade.suggestShelves(2L, 10)).willReturn(List.of(suggestion));

        mockMvc.perform(get("/admin/inventory/new")
                        .param("productId", "2")
                        .param("quantity", "10"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/inventory/inbound-form"))
                .andExpect(model().attribute("suggestionRequested", true))
                .andExpect(model().attribute("shelfSuggestions", List.of(suggestion)))
                .andExpect(content().string(containsString("A-01-1")))
                .andExpect(content().string(containsString("Ajánlott")));

        verify(adminViewFacade).suggestShelves(2L, 10);
    }

    @Test
    @DisplayName("GET /admin/inventory/new with explicit shelfId and non-positive quantity should default quantity to 1")
    void showInboundForm_withExplicitShelfAndInvalidQty_shouldHandleGracefully() throws Exception {
        given(adminViewFacade.suggestShelves(2L, 1)).willReturn(List.of());

        mockMvc.perform(get("/admin/inventory/new")
                        .param("productId", "2")
                        .param("quantity", "0")
                        .param("shelfId", "1"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/inventory/inbound-form"))
                .andExpect(model().attribute("suggestionRequested", true))
                .andExpect(content().string(containsString("Nem található megfelelő szabad kapacitású aktív polc")));
    }

    @Test
    @DisplayName("POST /admin/inventory/new with valid data should register inbound and redirect (302)")
    void registerInbound_withValidData_shouldRedirect() throws Exception {
        InboundResponse response = new InboundResponse(
                10L, 2L, "SKU-2044", "Szintetikus Motorolaj 5W30 4L",
                1L, "A-01-1", 2, "LOT-2026-NEW", LocalDate.of(2027, 6, 30), 10,
                new BigDecimal("488.000"), new BigDecimal("1.245000"),
                InventoryStatus.STORED, Instant.now()
        );
        given(adminViewFacade.registerInbound(any(InboundRequest.class))).willReturn(response);

        mockMvc.perform(post("/admin/inventory/new")
                        .param("productId", "2")
                        .param("shelfId", "1")
                        .param("tierLevel", "2")
                        .param("batchNumber", "LOT-2026-NEW")
                        .param("expirationDate", "2027-06-30")
                        .param("quantity", "10"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/inventory"))
                .andExpect(flash().attributeExists("successMessage"));

        verify(adminViewFacade).registerInbound(any(InboundRequest.class));
    }

    @Test
    @DisplayName("POST /admin/inventory/new with invalid fields should return form with validation errors")
    void registerInbound_withInvalidData_shouldReturnFormWithErrors() throws Exception {
        mockMvc.perform(post("/admin/inventory/new")
                        .param("tierLevel", "-1")
                        .param("batchNumber", "")
                        .param("quantity", "0"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/inventory/inbound-form"))
                .andExpect(model().hasErrors())
                .andExpect(model().attributeHasFieldErrors(
                        "inboundRequest", "productId", "shelfId", "tierLevel", "batchNumber", "quantity"
                ));

        verify(adminViewFacade, never()).registerInbound(any());
    }

    @Test
    @DisplayName("POST /admin/inventory/new when facade rejects business rule should return form with errorMessage")
    void registerInbound_withBusinessError_shouldReturnFormWithErrorMessage() throws Exception {
        given(adminViewFacade.suggestShelves(2L, 500)).willReturn(List.of());
        given(adminViewFacade.registerInbound(any(InboundRequest.class)))
                .willThrow(new IllegalArgumentException("A választott polc súly- vagy térfogatkapacitása nem elegendő."));

        mockMvc.perform(post("/admin/inventory/new")
                        .param("productId", "2")
                        .param("shelfId", "1")
                        .param("tierLevel", "0")
                        .param("batchNumber", "LOT-BIG")
                        .param("quantity", "500"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/inventory/inbound-form"))
                .andExpect(model().attribute("errorMessage", "A választott polc súly- vagy térfogatkapacitása nem elegendő."))
                .andExpect(content().string(containsString("súly- vagy térfogatkapacitása nem elegendő")));
    }

    @Test
    @DisplayName("GET /admin/inventory/new when productId is not found should redirect to /admin/inventory with flash errorMessage")
    void showInboundForm_whenProductNotFound_shouldRedirectWithFlashError() throws Exception {
        ResourceNotFoundException notFound = ResourceNotFoundException.of("Product", 999L);
        given(adminViewFacade.suggestShelves(999L, 5)).willThrow(notFound);

        mockMvc.perform(get("/admin/inventory/new")
                        .param("productId", "999")
                        .param("quantity", "5"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/inventory"))
                .andExpect(flash().attribute("errorMessage", notFound.getMessage()));
    }

    @Test
    @DisplayName("POST /admin/inventory/new when productId is not found should gracefully render form with errorMessage")
    void registerInbound_whenProductNotFound_shouldReturnFormWithErrorMessage() throws Exception {
        ResourceNotFoundException notFound = ResourceNotFoundException.of("Product", 999L);
        given(adminViewFacade.registerInbound(any(InboundRequest.class))).willThrow(notFound);
        given(adminViewFacade.suggestShelves(999L, 5)).willThrow(notFound);

        mockMvc.perform(post("/admin/inventory/new")
                        .param("productId", "999")
                        .param("shelfId", "1")
                        .param("tierLevel", "0")
                        .param("batchNumber", "LOT-MISS")
                        .param("quantity", "5"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/inventory/inbound-form"))
                .andExpect(model().attribute("errorMessage", notFound.getMessage()))
                .andExpect(model().attribute("shelfSuggestions", List.of()));
    }
}

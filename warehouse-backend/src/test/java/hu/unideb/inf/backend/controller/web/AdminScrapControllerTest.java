package hu.unideb.inf.backend.controller.web;

import hu.unideb.inf.backend.config.ClockConfig;
import hu.unideb.inf.backend.service.facade.AdminViewFacade;
import hu.unideb.inf.backend.service.facade.dto.InventoryViewDto;
import hu.unideb.inf.core.dto.AuditLogResponse;
import hu.unideb.inf.core.dto.ScrapRequest;
import hu.unideb.inf.core.enums.InventoryStatus;
import hu.unideb.inf.core.enums.MovementType;
import hu.unideb.inf.core.enums.ZoneType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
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

@WebMvcTest(AdminScrapController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(ClockConfig.class)
class AdminScrapControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AdminViewFacade adminViewFacade;

    private InventoryViewDto expiredItem;
    private InventoryViewDto reservedOnlyItem;
    private AuditLogResponse historyEntry;

    @BeforeEach
    void setUp() {
        Instant now = Instant.parse("2026-10-14T15:45:00Z");
        LocalDate today = LocalDate.now();

        expiredItem = new InventoryViewDto(
                1L, 1L, "SKU-1092", "Fékfolyadék DOT4 500ml", ZoneType.HAZARDOUS,
                5L, "C-01-1", "Z-HAZ-C", 0, "LOT-DOT4-2026-01",
                today.minusDays(10), 15, 0, InventoryStatus.STORED, now
        );
        reservedOnlyItem = new InventoryViewDto(
                2L, 3L, "SKU-3011", "Hűtőfolyadék", ZoneType.CHILLED,
                3L, "B-01-1", "Z-CHILL-B", 0, "LOT-COOL-RES",
                today.minusDays(2), 5, 5, InventoryStatus.STORED, now
        );
        historyEntry = new AuditLogResponse(
                1L, MovementType.SCRAP, 1L, "SKU-1092", "Fékfolyadék DOT4 500ml",
                1L, 5L, "C-01-1", 0, null, null, null,
                4, "Sérült csomagolás", null, 1L, "Adminisztrátor", now
        );

        given(adminViewFacade.getCurrentUsername()).willReturn("Adminisztrátor");
        given(adminViewFacade.getCurrentUserRole()).willReturn("Diszpécser");
        given(adminViewFacade.getExpiredInventoryItems()).willReturn(List.of(expiredItem, reservedOnlyItem));
        given(adminViewFacade.getInventoryItems(null, null, null)).willReturn(List.of(expiredItem, reservedOnlyItem));
        given(adminViewFacade.getScrapHistory()).willReturn(List.of(historyEntry));
    }

    @Test
    @DisplayName("GET /admin/scrap should return 200 OK with expired items, scrap form and history")
    void showScrapView_shouldReturn200WithSections() throws Exception {
        mockMvc.perform(get("/admin/scrap").param("inventoryId", "1"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/scrap/list"))
                .andExpect(model().attribute("activeMenu", "scrap"))
                .andExpect(model().attributeExists("expiredItems", "inventoryItems", "scrapHistory", "scrapRequest"))
                .andExpect(content().string(containsString("LOT-DOT4-2026-01")))
                .andExpect(content().string(containsString("Sérült csomagolás")))
                .andExpect(content().string(containsString("Selejtezés Rögzítése")));
    }

    @Test
    @DisplayName("POST /admin/scrap with valid quantity and non-blank reason should scrap and redirect (302)")
    void submitScrap_withValidReason_shouldRedirect() throws Exception {
        AuditLogResponse created = new AuditLogResponse(
                2L, MovementType.SCRAP, 1L, "SKU-1092", "Fékfolyadék DOT4 500ml",
                1L, 5L, "C-01-1", 0, null, null, null,
                5, "Lejárt szavatossági idő", null, 1L, "Adminisztrátor", Instant.now()
        );
        given(adminViewFacade.scrapInventory(any(ScrapRequest.class))).willReturn(created);

        mockMvc.perform(post("/admin/scrap")
                        .param("inventoryId", "1")
                        .param("quantity", "5")
                        .param("reason", "Lejárt szavatossági idő"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/scrap"))
                .andExpect(flash().attributeExists("successMessage"));

        verify(adminViewFacade).scrapInventory(any(ScrapRequest.class));
    }

    @Test
    @DisplayName("POST /admin/scrap with blank reason should fail validation and stay on scrap page")
    void submitScrap_withoutReason_shouldReturnValidationError() throws Exception {
        mockMvc.perform(post("/admin/scrap")
                        .param("inventoryId", "1")
                        .param("quantity", "5")
                        .param("reason", "   "))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/scrap/list"))
                .andExpect(model().hasErrors())
                .andExpect(model().attributeHasFieldErrors("scrapRequest", "reason"));

        verify(adminViewFacade, never()).scrapInventory(any());
    }

    @Test
    @DisplayName("POST /admin/scrap with missing inventoryId or non-positive quantity should fail validation")
    void submitScrap_withInvalidQuantityOrInventory_shouldReturnValidationError() throws Exception {
        mockMvc.perform(post("/admin/scrap")
                        .param("quantity", "0")
                        .param("reason", ""))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/scrap/list"))
                .andExpect(model().hasErrors())
                .andExpect(model().attributeHasFieldErrors("scrapRequest", "inventoryId", "quantity", "reason"));

        verify(adminViewFacade, never()).scrapInventory(any());
    }

    @Test
    @DisplayName("POST /admin/scrap when facade rejects reserved stock scrap should display errorMessage")
    void submitScrap_whenExceedingAvailableStock_shouldShowErrorMessage() throws Exception {
        given(adminViewFacade.scrapInventory(any(ScrapRequest.class)))
                .willThrow(new IllegalArgumentException("A selejtezendő mennyiség meghaladja a nem lefoglalt elérhető készletet."));

        mockMvc.perform(post("/admin/scrap")
                        .param("inventoryId", "1")
                        .param("quantity", "100")
                        .param("reason", "Sérült"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/scrap/list"))
                .andExpect(model().attribute(
                        "errorMessage",
                        "A selejtezendő mennyiség meghaladja a nem lefoglalt elérhető készletet."
                ))
                .andExpect(content().string(containsString("nem lefoglalt elérhető készletet")));
    }
}

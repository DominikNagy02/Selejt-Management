package hu.unideb.inf.backend.controller.web;

import hu.unideb.inf.backend.config.ClockConfig;
import hu.unideb.inf.backend.service.facade.AdminViewFacade;
import hu.unideb.inf.backend.service.facade.dto.InventoryViewDto;
import hu.unideb.inf.backend.service.report.InventoryPdfExportService;
import hu.unideb.inf.core.dto.ShelfResponse;
import hu.unideb.inf.core.enums.InventoryStatus;
import hu.unideb.inf.core.enums.StorageType;
import hu.unideb.inf.core.enums.ZoneType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(AdminReportController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({ClockConfig.class, InventoryPdfExportService.class})
class AdminReportControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AdminViewFacade adminViewFacade;

    private InventoryViewDto hazardousItem;
    private InventoryViewDto normalItem;
    private ShelfResponse shelf;

    @BeforeEach
    void setUp() {
        Instant now = Instant.parse("2026-10-01T10:00:00Z");
        LocalDate today = LocalDate.now();

        hazardousItem = new InventoryViewDto(
                1L, 1L, "SKU-1092", "Fékfolyadék DOT4 500ml", ZoneType.HAZARDOUS,
                5L, "C-01-1", "Z-HAZ-C", 0, "LOT-DOT4-2026-01",
                today.minusDays(5), 15, 0, InventoryStatus.STORED, now
        );
        normalItem = new InventoryViewDto(
                2L, 2L, "SKU-2044", "Szintetikus Motorolaj 5W30 4L", ZoneType.NORMAL,
                2L, "A-02-1", "Z-NORM-A", 1, "LOT-44",
                today.plusDays(60), 40, 10, InventoryStatus.STORED, now
        );
        shelf = new ShelfResponse(
                2L, 1L, "Z-NORM-A", "A-02-1", StorageType.RACK, 4,
                new BigDecimal("1000.000"), new BigDecimal("3.000000"),
                new BigDecimal("450.000"), new BigDecimal("1.200000"),
                true, now, now
        );

        given(adminViewFacade.getCurrentUsername()).willReturn("Adminisztrátor");
        given(adminViewFacade.getCurrentUserRole()).willReturn("Diszpécser");
        given(adminViewFacade.getInventoryItems(null, null, null))
                .willReturn(List.of(hazardousItem, normalItem));
        given(adminViewFacade.getShelves()).willReturn(List.of(shelf));
    }

    @Test
    @DisplayName("GET /admin/reports/inventory-pdf should return application/pdf attachment starting with %PDF-")
    void exportInventoryPdf_shouldReturnValidPdfResponse() throws Exception {
        MvcResult result = mockMvc.perform(get("/admin/reports/inventory-pdf"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("attachment")))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("inventory-sheet-")))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString(".pdf")))
                .andReturn();

        byte[] pdfBytes = result.getResponse().getContentAsByteArray();
        assertThat(pdfBytes.length).isGreaterThan(100);
        assertThat(new String(pdfBytes, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
        verify(adminViewFacade).getInventoryItems(null, null, null);
    }

    @Test
    @DisplayName("GET /admin/reports/inventory-pdf with filter params should pass filters to facade")
    void exportInventoryPdf_withFilters_shouldForwardFilterParams() throws Exception {
        given(adminViewFacade.getInventoryItems("SKU-1092", 5L, ZoneType.HAZARDOUS))
                .willReturn(List.of(hazardousItem));

        MvcResult result = mockMvc.perform(get("/admin/reports/inventory-pdf")
                        .param("query", "SKU-1092")
                        .param("shelfId", "5")
                        .param("zoneType", "HAZARDOUS"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andReturn();

        byte[] pdfBytes = result.getResponse().getContentAsByteArray();
        assertThat(new String(pdfBytes, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
        verify(adminViewFacade).getInventoryItems("SKU-1092", 5L, ZoneType.HAZARDOUS);
    }

    @Test
    @DisplayName("GET /admin/reports/print-sheet should render printable count sheet with totals and write-in columns")
    void printSheet_shouldRenderPrintableInventoryCountSheet() throws Exception {
        mockMvc.perform(get("/admin/reports/print-sheet"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/reports/print-sheet"))
                .andExpect(model().attribute("activeMenu", "reports"))
                .andExpect(model().attribute("currentUsername", "Adminisztrátor"))
                .andExpect(model().attribute("currentUserRole", "Diszpécser"))
                .andExpect(model().attribute("query", ""))
                .andExpect(model().attribute("totalQuantity", 55))
                .andExpect(model().attribute("totalReserved", 10))
                .andExpect(model().attribute("totalAvailable", 45))
                .andExpect(model().attributeExists("today", "generatedAt", "items", "shelves"))
                .andExpect(content().string(containsString("Smart WMS – Fizikai Leltárív")))
                .andExpect(content().string(containsString("Tényleges db")))
                .andExpect(content().string(containsString("Eltérés")))
                .andExpect(content().string(containsString("Leltározást végezte")))
                .andExpect(content().string(containsString("SKU-1092")))
                .andExpect(content().string(containsString("LOT-44")))
                .andExpect(content().string(containsString("/admin/reports/inventory-pdf")));
    }

    @Test
    @DisplayName("GET /admin/reports/print-sheet with filters should forward filters and show filtered totals")
    void printSheet_withFilters_shouldRenderFilteredItems() throws Exception {
        given(adminViewFacade.getInventoryItems("LOT-44", 2L, ZoneType.NORMAL))
                .willReturn(List.of(normalItem));

        mockMvc.perform(get("/admin/reports/print-sheet")
                        .param("query", "LOT-44")
                        .param("shelfId", "2")
                        .param("zoneType", "NORMAL"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/reports/print-sheet"))
                .andExpect(model().attribute("query", "LOT-44"))
                .andExpect(model().attribute("selectedShelfId", 2L))
                .andExpect(model().attribute("selectedZoneType", ZoneType.NORMAL))
                .andExpect(model().attribute("totalQuantity", 40))
                .andExpect(model().attribute("totalReserved", 10))
                .andExpect(model().attribute("totalAvailable", 30))
                .andExpect(content().string(containsString("SKU-2044")));

        verify(adminViewFacade).getInventoryItems("LOT-44", 2L, ZoneType.NORMAL);
    }

    @Test
    @DisplayName("GET /admin/reports/print-sheet with empty inventory should render empty-state message")
    void printSheet_whenEmpty_shouldRenderEmptyState() throws Exception {
        given(adminViewFacade.getInventoryItems("NINCS", null, null)).willReturn(List.of());

        mockMvc.perform(get("/admin/reports/print-sheet").param("query", "NINCS"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/reports/print-sheet"))
                .andExpect(model().attribute("totalQuantity", 0))
                .andExpect(content().string(containsString("Nincs megjeleníthető készlettétel a leltáríven.")));
    }
}

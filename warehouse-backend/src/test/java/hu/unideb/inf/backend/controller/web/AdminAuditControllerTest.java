package hu.unideb.inf.backend.controller.web;

import hu.unideb.inf.backend.config.ClockConfig;
import hu.unideb.inf.backend.service.facade.AdminViewFacade;
import hu.unideb.inf.core.dto.AuditLogResponse;
import hu.unideb.inf.core.enums.MovementType;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

@WebMvcTest(AdminAuditController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(ClockConfig.class)
class AdminAuditControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AdminViewFacade adminViewFacade;

    private AuditLogResponse inboundEntry;
    private AuditLogResponse transferEntry;
    private AuditLogResponse pickingEntry;
    private AuditLogResponse scrapEntry;
    private AuditLogResponse adjustmentEntry;

    @BeforeEach
    void setUp() {
        inboundEntry = new AuditLogResponse(
                1L, MovementType.INBOUND, 2L, "SKU-2044", "Motorolaj 5W30",
                4L, null, null, null, 1L, "A-01-1", 2,
                60, "Beszállítói bevételezés", null, 2L, "dispatcher",
                Instant.parse("2026-10-12T09:00:00Z")
        );
        transferEntry = new AuditLogResponse(
                2L, MovementType.TRANSFER, 2L, "SKU-2044", "Motorolaj 5W30",
                2L, 1L, "A-01-1", 0, 2L, "A-02-1", 1,
                15, "Belső áthelyezés", 101L, 3L, "worker",
                Instant.parse("2026-10-15T08:20:00Z")
        );
        pickingEntry = new AuditLogResponse(
                3L, MovementType.PICKING, 3L, "SKU-3011", "Hűtőfolyadék",
                3L, 3L, "B-01-1", 0, null, null, null,
                10, "FEFO komissiózás", 102L, 3L, "worker",
                Instant.parse("2026-10-16T13:10:00Z")
        );
        scrapEntry = new AuditLogResponse(
                4L, MovementType.SCRAP, 1L, "SKU-1092", "Fékfolyadék DOT4",
                1L, 5L, "C-01-1", 0, null, null, null,
                4, "Sérült csomagolás", null, 1L, "Adminisztrátor",
                Instant.parse("2026-10-14T15:45:00Z")
        );
        adjustmentEntry = new AuditLogResponse(
                5L, MovementType.ADJUSTMENT, 1L, "SKU-1092", "Fékfolyadék DOT4",
                1L, 5L, "C-01-1", 0, 5L, "C-01-1", 0,
                1, "Leltári korrekció", null, 1L, "Adminisztrátor",
                Instant.parse("2026-10-17T09:40:00Z")
        );

        given(adminViewFacade.getCurrentUsername()).willReturn("Adminisztrátor");
        given(adminViewFacade.getCurrentUserRole()).willReturn("Diszpécser");
        given(adminViewFacade.getAuditLogs(null, null, null, null))
                .willReturn(List.of(adjustmentEntry, pickingEntry, transferEntry, scrapEntry, inboundEntry));
    }

    @Test
    @DisplayName("GET /admin/audit should return 200 OK and render all movement types")
    void listAuditLogs_withoutFilters_shouldRenderAllEntries() throws Exception {
        mockMvc.perform(get("/admin/audit"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/audit/list"))
                .andExpect(model().attribute("activeMenu", "audit"))
                .andExpect(model().attribute("totalMovedQuantity", 90))
                .andExpect(model().attribute("scrapCount", 1L))
                .andExpect(content().string(containsString("INBOUND")))
                .andExpect(content().string(containsString("TRANSFER")))
                .andExpect(content().string(containsString("PICKING")))
                .andExpect(content().string(containsString("SCRAP")))
                .andExpect(content().string(containsString("ADJUSTMENT")))
                .andExpect(content().string(containsString("Feladat #101")));
    }

    @Test
    @DisplayName("GET /admin/audit with movementType, sku and date range should forward filters to facade")
    void listAuditLogs_withFilters_shouldForwardToFacade() throws Exception {
        LocalDate from = LocalDate.of(2026, 10, 10);
        LocalDate to = LocalDate.of(2026, 10, 18);
        given(adminViewFacade.getAuditLogs(MovementType.SCRAP, "SKU-1092", from, to))
                .willReturn(List.of(scrapEntry));

        mockMvc.perform(get("/admin/audit")
                        .param("movementType", "SCRAP")
                        .param("sku", "SKU-1092")
                        .param("fromDate", "2026-10-10")
                        .param("toDate", "2026-10-18"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/audit/list"))
                .andExpect(model().attribute("selectedMovementType", MovementType.SCRAP))
                .andExpect(model().attribute("sku", "SKU-1092"))
                .andExpect(model().attribute("fromDate", from))
                .andExpect(model().attribute("toDate", to))
                .andExpect(model().attribute("totalMovedQuantity", 4))
                .andExpect(model().attribute("scrapCount", 1L))
                .andExpect(content().string(containsString("Sérült csomagolás")));

        verify(adminViewFacade).getAuditLogs(MovementType.SCRAP, "SKU-1092", from, to);
    }

    @Test
    @DisplayName("GET /admin/audit with fromDate after toDate should display errorMessage and skip facade query")
    void listAuditLogs_withInvalidDateRange_shouldShowError() throws Exception {
        mockMvc.perform(get("/admin/audit")
                        .param("fromDate", "2026-10-20")
                        .param("toDate", "2026-10-10"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/audit/list"))
                .andExpect(model().attributeExists("errorMessage"))
                .andExpect(model().attribute("totalMovedQuantity", 0))
                .andExpect(content().string(containsString("A kezdő dátum nem lehet későbbi a záró dátumnál.")));

        verify(adminViewFacade, never()).getAuditLogs(any(), any(), any(), any());
    }
}

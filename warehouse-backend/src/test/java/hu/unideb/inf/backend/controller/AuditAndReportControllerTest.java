package hu.unideb.inf.backend.controller;

import hu.unideb.inf.backend.config.ClockConfig;
import hu.unideb.inf.backend.service.audit.AuditEventResponse;
import hu.unideb.inf.backend.service.audit.AuditService;
import hu.unideb.inf.backend.service.report.InventoryPdfExportService;
import hu.unideb.inf.backend.service.report.MovementHistoryReportResponse;
import hu.unideb.inf.backend.service.report.ReportService;
import hu.unideb.inf.core.dto.AuditLogResponse;
import hu.unideb.inf.core.dto.InventorySummaryItemDto;
import hu.unideb.inf.core.dto.PageResponse;
import hu.unideb.inf.core.enums.MovementType;
import hu.unideb.inf.core.enums.ZoneType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {AuditLogController.class, ReportController.class})
@AutoConfigureMockMvc(addFilters = false)
@Import({GlobalExceptionHandler.class, ClockConfig.class})
class AuditAndReportControllerTest {

    private static final Instant FROM = Instant.parse("2026-11-01T00:00:00Z");
    private static final Instant TO = Instant.parse("2026-11-30T23:59:59Z");

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AuditService auditService;

    @MockBean
    private ReportService reportService;

    @MockBean
    private InventoryPdfExportService inventoryPdfExportService;

    @Test
    void auditLogAndReportEndpointsReturnExpectedDataAndMapErrors() throws Exception {
        AuditLogResponse movement = new AuditLogResponse(
                1L, MovementType.INBOUND, 10L, "SKU-1", "Termék", 50L,
                null, null, null, 5L, "S-01", 0, 20, null, null, 2L, "worker1", FROM
        );
        AuditEventResponse event = new AuditEventResponse(
                2L, "TASK", 99L, "COMPLETED", "type=PICKING", 2L, "worker1", FROM
        );
        InventorySummaryItemDto summary = new InventorySummaryItemDto(
                10L, "SKU-1", "Termék", 20, 4, 16, 25, true
        );
        MovementHistoryReportResponse report = new MovementHistoryReportResponse(
                FROM,
                TO,
                1,
                20,
                Map.of(MovementType.INBOUND, new MovementHistoryReportResponse.MovementTypeSummary(1, 20)),
                new PageResponse<>(List.of(movement), 0, 50, 1, 1, true, true)
        );
        byte[] samplePdf = "%PDF-1.4 sample".getBytes(StandardCharsets.US_ASCII);

        when(auditService.findMovements(
                eq(MovementType.INBOUND), eq(10L), eq(3L), eq(5L), eq(99L), eq(2L), eq(FROM), eq(TO), any(Pageable.class)
        )).thenReturn(new PageResponse<>(List.of(movement), 0, 20, 1, 1, true, true));

        when(auditService.findMovements(
                eq(null), eq(null), eq(null), eq(null), eq(null), eq(null), eq(TO), eq(FROM), any(Pageable.class)
        )).thenThrow(new IllegalArgumentException("A kezdő időpont nem lehet későbbi."));

        when(auditService.findEvents(eq("TASK"), eq(99L), eq(2L), eq(FROM), eq(TO), any(Pageable.class)))
                .thenReturn(new PageResponse<>(List.of(event), 0, 20, 1, 1, true, true));

        when(reportService.inventorySummary(1L, ZoneType.NORMAL, true)).thenReturn(List.of(summary));
        when(inventoryPdfExportService.exportInventorySummary(List.of(summary))).thenReturn(samplePdf);
        when(inventoryPdfExportService.buildFilename("inventory-report"))
                .thenReturn("inventory-report-2026-11-15.pdf");
        when(reportService.movementHistory(eq(MovementType.INBOUND), eq(10L), eq(FROM), eq(TO), any(Pageable.class)))
                .thenReturn(report);

        mockMvc.perform(get("/api/v1/audit-log")
                        .param("movementType", "INBOUND")
                        .param("productId", "10")
                        .param("lotId", "3")
                        .param("shelfId", "5")
                        .param("taskId", "99")
                        .param("performedBy", "2")
                        .param("from", FROM.toString())
                        .param("to", TO.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].movementType").value("INBOUND"))
                .andExpect(jsonPath("$.content[0].performedByUsername").value("worker1"));

        mockMvc.perform(get("/api/v1/audit-log")
                        .param("from", TO.toString())
                        .param("to", FROM.toString()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("https://smartwms.hu/errors/invalid-parameter"));

        mockMvc.perform(get("/api/v1/audit-log/events")
                        .param("entityType", "TASK")
                        .param("entityId", "99")
                        .param("performedBy", "2")
                        .param("from", FROM.toString())
                        .param("to", TO.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].action").value("COMPLETED"));

        mockMvc.perform(get("/api/v1/reports/inventory-summary")
                        .param("warehouseId", "1")
                        .param("zoneType", "NORMAL")
                        .param("belowMinimumOnly", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].productSku").value("SKU-1"))
                .andExpect(jsonPath("$[0].belowMinimum").value(true));

        mockMvc.perform(get("/api/v1/reports/inventory-pdf")
                        .param("warehouseId", "1")
                        .param("zoneType", "NORMAL")
                        .param("belowMinimumOnly", "true"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("inventory-report-2026-11-15.pdf")))
                .andExpect(content().bytes(samplePdf));

        mockMvc.perform(get("/api/v1/reports/movement-history")
                        .param("movementType", "INBOUND")
                        .param("productId", "10")
                        .param("from", FROM.toString())
                        .param("to", TO.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalMovements").value(1))
                .andExpect(jsonPath("$.totalQuantity").value(20))
                .andExpect(jsonPath("$.totalsByType.INBOUND.count").value(1));
    }
}

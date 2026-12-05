package hu.unideb.inf.backend.controller;

import hu.unideb.inf.backend.service.report.MovementHistoryReportResponse;
import hu.unideb.inf.backend.service.report.ReportService;
import hu.unideb.inf.core.dto.InventorySummaryItemDto;
import hu.unideb.inf.core.enums.MovementType;
import hu.unideb.inf.core.enums.ZoneType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = Objects.requireNonNull(reportService, "reportService must not be null");
    }

    @GetMapping("/inventory-summary")
    public List<InventorySummaryItemDto> inventorySummary(
            @RequestParam(name = "warehouseId", required = false) Long warehouseId,
            @RequestParam(name = "zoneType", required = false) ZoneType zoneType,
            @RequestParam(name = "belowMinimumOnly", required = false) Boolean belowMinimumOnly
    ) {
        return reportService.inventorySummary(warehouseId, zoneType, belowMinimumOnly);
    }

    @GetMapping("/movement-history")
    public MovementHistoryReportResponse movementHistory(
            @RequestParam(name = "movementType", required = false) MovementType movementType,
            @RequestParam(name = "productId", required = false) Long productId,
            @RequestParam(name = "from", required = false) Instant from,
            @RequestParam(name = "to", required = false) Instant to,
            @PageableDefault(size = 50) Pageable pageable
    ) {
        return reportService.movementHistory(movementType, productId, from, to, pageable);
    }
}

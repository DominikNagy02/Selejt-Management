package hu.unideb.inf.backend.service.report;

import hu.unideb.inf.core.dto.AuditLogResponse;
import hu.unideb.inf.core.dto.PageResponse;
import hu.unideb.inf.core.enums.MovementType;

import java.time.Instant;
import java.util.Map;

public record MovementHistoryReportResponse(
        Instant from,
        Instant to,
        long totalMovements,
        long totalQuantity,
        Map<MovementType, MovementTypeSummary> totalsByType,
        PageResponse<AuditLogResponse> movements
) {
    public record MovementTypeSummary(long count, long totalQuantity) {
    }
}

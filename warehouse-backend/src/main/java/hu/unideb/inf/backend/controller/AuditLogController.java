package hu.unideb.inf.backend.controller;

import hu.unideb.inf.backend.service.audit.AuditEventResponse;
import hu.unideb.inf.backend.service.audit.AuditService;
import hu.unideb.inf.core.dto.AuditLogResponse;
import hu.unideb.inf.core.dto.PageResponse;
import hu.unideb.inf.core.enums.MovementType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Objects;

@RestController
@RequestMapping("/api/v1/audit-log")
public class AuditLogController {

    private final AuditService auditService;

    public AuditLogController(AuditService auditService) {
        this.auditService = Objects.requireNonNull(auditService, "auditService must not be null");
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public PageResponse<AuditLogResponse> findMovements(
            @RequestParam(name = "movementType", required = false) MovementType movementType,
            @RequestParam(name = "productId", required = false) Long productId,
            @RequestParam(name = "lotId", required = false) Long lotId,
            @RequestParam(name = "shelfId", required = false) Long shelfId,
            @RequestParam(name = "taskId", required = false) Long taskId,
            @RequestParam(name = "performedBy", required = false) Long performedBy,
            @RequestParam(name = "from", required = false) Instant from,
            @RequestParam(name = "to", required = false) Instant to,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return auditService.findMovements(
                movementType,
                productId,
                lotId,
                shelfId,
                taskId,
                performedBy,
                from,
                to,
                pageable
        );
    }

    @GetMapping("/events")
    @PreAuthorize("hasAnyRole('ADMIN', 'DISPATCHER')")
    public PageResponse<AuditEventResponse> findEvents(
            @RequestParam(name = "entityType", required = false) String entityType,
            @RequestParam(name = "entityId", required = false) Long entityId,
            @RequestParam(name = "performedBy", required = false) Long performedBy,
            @RequestParam(name = "from", required = false) Instant from,
            @RequestParam(name = "to", required = false) Instant to,
            @PageableDefault(size = 20) Pageable pageable
    ) {
        return auditService.findEvents(entityType, entityId, performedBy, from, to, pageable);
    }
}

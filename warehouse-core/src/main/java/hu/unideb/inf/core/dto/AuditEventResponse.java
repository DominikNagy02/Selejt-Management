package hu.unideb.inf.core.dto;

import java.time.Instant;

public record AuditEventResponse(
        Long id,
        String entityType,
        Long entityId,
        String action,
        String details,
        Long performedById,
        String performedByUsername,
        Instant createdAt
) {
}

package hu.unideb.inf.backend.service.facade.dto;

import hu.unideb.inf.core.enums.InventoryStatus;
import hu.unideb.inf.core.enums.ZoneType;

import java.time.Instant;
import java.time.LocalDate;

public record InventoryViewDto(
        Long id,
        Long productId,
        String productSku,
        String productName,
        ZoneType requiredZoneType,
        Long shelfId,
        String shelfCode,
        String zoneCode,
        int tierLevel,
        String batchNumber,
        LocalDate expirationDate,
        int quantity,
        int reservedQuantity,
        InventoryStatus status,
        Instant receivedAt
) {

    public int getAvailableQuantity() {
        return Math.max(0, quantity - reservedQuantity);
    }

    public boolean isExpired(LocalDate today) {
        return expirationDate != null && today != null && expirationDate.isBefore(today);
    }

    public boolean isExpiringSoon(LocalDate today) {
        return expirationDate != null
                && today != null
                && !expirationDate.isBefore(today)
                && !expirationDate.isAfter(today.plusDays(14));
    }

    public String getExpiryBadgeClass(LocalDate today) {
        if (expirationDate == null) {
            return "bg-light text-muted border";
        }
        if (isExpired(today)) {
            return "bg-danger-subtle text-danger border border-danger-subtle";
        }
        if (isExpiringSoon(today)) {
            return "bg-warning-subtle text-warning-emphasis border border-warning-subtle";
        }
        return "bg-success-subtle text-success border border-success-subtle";
    }

    public String getExpiryLabel(LocalDate today) {
        if (expirationDate == null) {
            return "Nincs lejárat";
        }
        if (isExpired(today)) {
            return "Lejárt";
        }
        if (isExpiringSoon(today)) {
            return "Hamarosan lejár";
        }
        return "Érvényes";
    }
}

package hu.unideb.inf.backend.service.facade.dto;

import hu.unideb.inf.core.dto.ShelfResponse;

import java.math.BigDecimal;
import java.math.RoundingMode;

public record ShelfViewDto(
        ShelfResponse shelf,
        int weightPercentage,
        int volumePercentage,
        int utilizationPercentage
) {
    public static ShelfViewDto from(ShelfResponse shelf) {
        int weightPct = computePercentage(shelf.currentWeightKg(), shelf.maxWeightKg());
        int volumePct = computePercentage(shelf.currentVolumeM3(), shelf.maxVolumeM3());
        int overallPct = Math.max(weightPct, volumePct);
        return new ShelfViewDto(shelf, weightPct, volumePct, overallPct);
    }

    private static int computePercentage(BigDecimal current, BigDecimal max) {
        if (current == null || max == null || max.compareTo(BigDecimal.ZERO) <= 0) {
            return 0;
        }
        return current.multiply(BigDecimal.valueOf(100))
                .divide(max, 0, RoundingMode.HALF_UP)
                .intValue();
    }

    public ShelfResponse getShelf() {
        return shelf;
    }

    public int getWeightPercentage() {
        return weightPercentage;
    }

    public int getVolumePercentage() {
        return volumePercentage;
    }

    public int getUtilizationPercentage() {
        return utilizationPercentage;
    }

    public int getBarWidthPercentage() {
        return Math.max(0, Math.min(100, utilizationPercentage));
    }

    public String getUtilizationBarClass() {
        if (utilizationPercentage > 90) {
            return "bg-danger";
        }
        if (utilizationPercentage >= 70) {
            return "bg-warning";
        }
        return "bg-success";
    }

    public String getUtilizationBadgeClass() {
        if (utilizationPercentage > 90) {
            return "bg-danger-subtle text-danger border border-danger-subtle";
        }
        if (utilizationPercentage >= 70) {
            return "bg-warning-subtle text-warning-emphasis border border-warning-subtle";
        }
        return "bg-success-subtle text-success border border-success-subtle";
    }

    public String getUtilizationLabel() {
        if (utilizationPercentage > 90) {
            return "Kritikus (>90%)";
        }
        if (utilizationPercentage >= 70) {
            return "Magas (70–90%)";
        }
        return "Normál (<70%)";
    }
}

package hu.unideb.inf.backend.service.facade.dto;

import java.math.BigDecimal;
import java.math.RoundingMode;

public record ZoneLoadDto(
        String name,
        BigDecimal currentWeight,
        BigDecimal maxWeight,
        int percentage,
        boolean critical,
        String progressBarClass,
        String detailsTextClass
) {
    public String getDisplayDetails() {
        BigDecimal safeCurrent = currentWeight != null ? currentWeight : BigDecimal.ZERO;
        BigDecimal safeMax = maxWeight != null ? maxWeight : BigDecimal.ZERO;
        return String.format(
                "%s / %s kg (%d%%%s)",
                safeCurrent.setScale(0, RoundingMode.HALF_UP).toPlainString(),
                safeMax.setScale(0, RoundingMode.HALF_UP).toPlainString(),
                percentage,
                critical ? " - Kritikus!" : ""
        );
    }
}

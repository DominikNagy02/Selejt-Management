package hu.unideb.inf.backend.service.facade.dto;

public record StockAlertDto(
        String title,
        String badgeText,
        String badgeSeverity,
        String location,
        String actionLabel
) {
}

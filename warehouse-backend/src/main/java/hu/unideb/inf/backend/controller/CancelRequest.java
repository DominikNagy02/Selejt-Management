package hu.unideb.inf.backend.controller;

import hu.unideb.inf.shared.schemas.ValidationConstants;
import jakarta.validation.constraints.Size;

public record CancelRequest(
        @Size(max = ValidationConstants.REASON_MAX_LENGTH)
        String reason
) {
    public static String resolveReason(String queryReason, CancelRequest body) {
        if (queryReason != null && !queryReason.isBlank()) {
            return queryReason;
        }
        return body != null ? body.reason() : queryReason;
    }
}

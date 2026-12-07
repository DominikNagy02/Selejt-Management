package hu.unideb.inf.backend.controller;

import hu.unideb.inf.shared.schemas.ValidationConstants;
import jakarta.validation.constraints.Size;

public record CancelRequest(
        @Size(max = ValidationConstants.REASON_MAX_LENGTH)
        String reason
) {
    public static String resolveReason(String queryReason, CancelRequest body) {
        String resolved = (queryReason != null && !queryReason.isBlank())
                ? queryReason
                : (body != null ? body.reason() : queryReason);
        if (resolved != null && resolved.length() > ValidationConstants.REASON_MAX_LENGTH) {
            throw new IllegalArgumentException(
                    "A megszakítás indoklása legfeljebb "
                            + ValidationConstants.REASON_MAX_LENGTH
                            + " karakter lehet."
            );
        }
        return resolved;
    }
}

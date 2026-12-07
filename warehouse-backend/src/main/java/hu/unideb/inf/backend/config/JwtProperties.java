package hu.unideb.inf.backend.config;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.nio.charset.StandardCharsets;

@Validated
@ConfigurationProperties(prefix = "wms.security.jwt")
public record JwtProperties(
        @NotBlank @Size(min = 32) String secret,
        @Positive long expirationSeconds
) {
    public static final int MIN_SECRET_BYTES = 32;

    @AssertTrue(message = "JWT secret must be at least 32 bytes in UTF-8")
    public boolean isSecretAtLeast32Bytes() {
        return secret == null || secret.getBytes(StandardCharsets.UTF_8).length >= MIN_SECRET_BYTES;
    }
}

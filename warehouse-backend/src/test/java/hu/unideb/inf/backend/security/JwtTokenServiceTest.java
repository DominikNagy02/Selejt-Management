package hu.unideb.inf.backend.security;

import hu.unideb.inf.backend.config.JwtProperties;
import hu.unideb.inf.core.enums.Role;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtTokenServiceTest {

    private static final String SECRET = "smart-wms-test-jwt-secret-key-at-least-32-chars";
    private static final String OTHER_SECRET = "another-secret-key-for-signature-mismatch-test-32";
    private static final long EXPIRATION_SECONDS = 3600L;
    private static final Instant FIXED_NOW = Instant.parse("2026-10-20T14:30:00Z");

    private final JwtProperties properties = new JwtProperties(SECRET, EXPIRATION_SECONDS);
    private final Clock fixedClock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    private final JwtTokenService jwtTokenService = new JwtTokenService(properties, fixedClock);

    @Test
    void generatesAndParsesValidTokenWithExpectedClaimsAndExpiration() {
        String token = jwtTokenService.generateToken("admin", Role.ADMIN);

        assertNotNull(token);
        assertTrue(jwtTokenService.isValid(token));
        assertEquals("admin", jwtTokenService.extractUsername(token));
        assertEquals(Role.ADMIN, jwtTokenService.extractRole(token));
        assertEquals(FIXED_NOW.plusSeconds(EXPIRATION_SECONDS), jwtTokenService.extractExpiration(token));
    }

    @Test
    void supportsAllRolesInJwtClaims() {
        for (Role role : Role.values()) {
            String token = jwtTokenService.generateToken("user_" + role.name().toLowerCase(), role);
            assertTrue(jwtTokenService.isValid(token));
            assertEquals(role, jwtTokenService.extractRole(token));
        }
    }

    @Test
    void rejectsExpiredTokenBasedOnClock() {
        String token = jwtTokenService.generateToken("worker", Role.WORKER);

        JwtTokenService futureService = new JwtTokenService(
                properties,
                Clock.fixed(FIXED_NOW.plusSeconds(EXPIRATION_SECONDS + 1), ZoneOffset.UTC)
        );

        assertFalse(futureService.isValid(token));
        assertThrows(ExpiredJwtException.class, () -> futureService.extractUsername(token));
    }

    @Test
    void rejectsTokenSignedWithDifferentSecretAndMalformedTokens() {
        JwtTokenService otherService = new JwtTokenService(
                new JwtProperties(OTHER_SECRET, EXPIRATION_SECONDS),
                fixedClock
        );
        String foreignToken = otherService.generateToken("dispatcher", Role.DISPATCHER);

        assertFalse(jwtTokenService.isValid(foreignToken));
        assertFalse(jwtTokenService.isValid("not.a.valid.jwt"));
        assertFalse(jwtTokenService.isValid("   "));
        assertFalse(jwtTokenService.isValid(null));
    }

    @Test
    void rejectsTokensWithMissingOrInvalidSubjectOrRoleClaims() {
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        Date issued = Date.from(FIXED_NOW);
        Date exp = Date.from(FIXED_NOW.plusSeconds(EXPIRATION_SECONDS));

        String missingSubject = Jwts.builder()
                .claim("role", Role.ADMIN.name())
                .issuedAt(issued)
                .expiration(exp)
                .signWith(key, Jwts.SIG.HS256)
                .compact();
        String blankSubject = Jwts.builder()
                .subject("   ")
                .claim("role", Role.ADMIN.name())
                .issuedAt(issued)
                .expiration(exp)
                .signWith(key, Jwts.SIG.HS256)
                .compact();
        String missingRole = Jwts.builder()
                .subject("admin")
                .issuedAt(issued)
                .expiration(exp)
                .signWith(key, Jwts.SIG.HS256)
                .compact();
        String blankRole = Jwts.builder()
                .subject("admin")
                .claim("role", " ")
                .issuedAt(issued)
                .expiration(exp)
                .signWith(key, Jwts.SIG.HS256)
                .compact();
        String unknownRole = Jwts.builder()
                .subject("admin")
                .claim("role", "SUPERUSER")
                .issuedAt(issued)
                .expiration(exp)
                .signWith(key, Jwts.SIG.HS256)
                .compact();

        assertFalse(jwtTokenService.isValid(missingSubject));
        assertFalse(jwtTokenService.isValid(blankSubject));
        assertFalse(jwtTokenService.isValid(missingRole));
        assertFalse(jwtTokenService.isValid(blankRole));
        assertFalse(jwtTokenService.isValid(unknownRole));

        assertThrows(IllegalArgumentException.class, () -> jwtTokenService.extractRole(missingRole));
        assertThrows(IllegalArgumentException.class, () -> jwtTokenService.extractRole(blankRole));
        assertThrows(IllegalArgumentException.class, () -> jwtTokenService.extractRole(unknownRole));
    }

    @Test
    void rejectsInvalidArgumentsWhenGeneratingTokenAndValidatesSecretByteLength() {
        assertThrows(IllegalArgumentException.class, () -> jwtTokenService.generateToken(null, Role.ADMIN));
        assertThrows(IllegalArgumentException.class, () -> jwtTokenService.generateToken("  ", Role.ADMIN));
        assertThrows(NullPointerException.class, () -> jwtTokenService.generateToken("admin", null));

        assertTrue(new JwtProperties(SECRET, EXPIRATION_SECONDS).isSecretAtLeast32Bytes());
        assertTrue(new JwtProperties(null, EXPIRATION_SECONDS).isSecretAtLeast32Bytes());
        assertFalse(new JwtProperties("too-short-secret", EXPIRATION_SECONDS).isSecretAtLeast32Bytes());
    }
}

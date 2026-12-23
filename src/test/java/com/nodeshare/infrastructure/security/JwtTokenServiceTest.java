package com.nodeshare.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.nodeshare.application.port.AuthenticatedUser;
import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.exception.UnauthorizedOperationException;
import com.nodeshare.domain.model.User;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Unit tests for {@link JwtTokenService}.
 */
class JwtTokenServiceTest {

    private static final String VALID_SECRET = "unit-test-hmac-sha256-secret-key-with-at-least-32-bytes";
    private static final String OTHER_SECRET = "different-hmac-sha256-secret-key-with-at-least-32-bytes";

    @Test
    void generatesAndValidatesHs256TokenAndMapsSpringAuthentication() {
        Instant now = Instant.parse("2026-06-15T10:00:00Z");
        Clock fixedClock = Clock.fixed(now, ZoneOffset.UTC);
        JwtTokenService service = new JwtTokenService(new JwtProperties(VALID_SECRET, 3600L), fixedClock);

        User user = User.reconstitute(
                7L,
                "alice@nodeshare.test",
                "$2a$10$validHashValue",
                new BigDecimal("50.00"),
                true,
                false);

        String token = service.generateToken(user);
        AuthenticatedUser principal = service.validateAndExtract(token);

        assertThat(service.expirationSeconds()).isEqualTo(3600L);
        assertThat(principal).isEqualTo(new AuthenticatedUser(7L, "alice@nodeshare.test", true, false));

        Jwt decodedJwt = service.jwtDecoder().decode(token);
        AbstractAuthenticationToken auth = service.toAuthentication(decodedJwt);
        assertThat(auth.getPrincipal()).isEqualTo(principal);
        assertThat(auth.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .containsExactly("ROLE_PROVIDER");
    }

    @Test
    void rejectsExpiredTamperedAndWrongKeyTokensDeterministically() {
        Instant issuedAt = Instant.parse("2026-06-15T10:00:00Z");
        JwtTokenService issuer = new JwtTokenService(
                new JwtProperties(VALID_SECRET, 900L),
                Clock.fixed(issuedAt, ZoneOffset.UTC));
        User user = User.reconstitute(
                12L,
                "bob@nodeshare.test",
                "$2a$10$validHashValue",
                new BigDecimal("10.00"),
                true,
                true);

        String token = issuer.generateToken(user);

        JwtTokenService beforeExpiry = new JwtTokenService(
                new JwtProperties(VALID_SECRET, 900L),
                Clock.fixed(issuedAt.plusSeconds(899L), ZoneOffset.UTC));
        assertThat(beforeExpiry.validateAndExtract(token).userId()).isEqualTo(12L);

        JwtTokenService atExpiry = new JwtTokenService(
                new JwtProperties(VALID_SECRET, 900L),
                Clock.fixed(issuedAt.plusSeconds(900L), ZoneOffset.UTC));
        assertThrows(UnauthorizedOperationException.class, () -> atExpiry.validateAndExtract(token));

        JwtTokenService wrongKeyVerifier = new JwtTokenService(
                new JwtProperties(OTHER_SECRET, 900L),
                Clock.fixed(issuedAt, ZoneOffset.UTC));
        assertThrows(UnauthorizedOperationException.class, () -> wrongKeyVerifier.validateAndExtract(token));

        String tampered = token.substring(0, token.length() - 2) + "aa";
        assertThrows(UnauthorizedOperationException.class, () -> issuer.validateAndExtract(tampered));
        assertThrows(UnauthorizedOperationException.class, () -> issuer.validateAndExtract("not-a-jwt"));
        assertThrows(UnauthorizedOperationException.class, () -> issuer.validateAndExtract("   "));
    }

    @Test
    void rejectsShortSecretsNegativeExpirationAndUnpersistedUsers() {
        Clock clock = Clock.fixed(Instant.parse("2026-06-15T10:00:00Z"), ZoneOffset.UTC);

        assertThrows(
                DomainValidationException.class,
                () -> new JwtTokenService(new JwtProperties("too-short-secret-31-bytes-12345", 3600L), clock));
        assertThrows(
                DomainValidationException.class,
                () -> new JwtTokenService(new JwtProperties(VALID_SECRET, -10L), clock));

        JwtTokenService service = new JwtTokenService(new JwtProperties(VALID_SECRET, 3600L), clock);
        User unpersisted = User.register("new@nodeshare.test", "$2a$10$hash");
        assertThrows(DomainValidationException.class, () -> service.generateToken(unpersisted));
    }
}

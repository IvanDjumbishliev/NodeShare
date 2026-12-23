package com.nodeshare.infrastructure.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import com.nodeshare.application.port.AuthenticatedUser;
import com.nodeshare.application.port.TokenProvider;
import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.exception.UnauthorizedOperationException;
import com.nodeshare.domain.model.User;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Service;

/**
 * Nimbus-backed HS256 implementation of {@link TokenProvider} with deterministic {@link Clock} validation.
 */
@Service
public class JwtTokenService implements TokenProvider {

    private static final int MIN_SECRET_BYTES = 32;
    private static final long DEFAULT_EXPIRATION_SECONDS = 86_400L;
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String CLAIM_EMAIL = "email";
    private static final String CLAIM_PROVIDER = "provider";
    private static final String CLAIM_CUSTOMER = "customer";

    private final Clock clock;
    private final long expirationSeconds;
    private final JwtEncoder jwtEncoder;
    private final JwtDecoder jwtDecoder;

    public JwtTokenService(JwtProperties properties, Clock clock) {
        if (properties == null || properties.secret() == null) {
            throw new DomainValidationException("JWT secret must be configured");
        }
        if (clock == null) {
            throw new DomainValidationException("Clock must not be null");
        }
        byte[] secretBytes = properties.secret().getBytes(StandardCharsets.UTF_8);
        if (secretBytes.length < MIN_SECRET_BYTES) {
            throw new DomainValidationException(
                    "JWT secret must be at least " + MIN_SECRET_BYTES + " UTF-8 bytes");
        }
        long configuredExpiration = properties.expirationSeconds() == 0L
                ? DEFAULT_EXPIRATION_SECONDS
                : properties.expirationSeconds();
        if (configuredExpiration < 0L) {
            throw new DomainValidationException("JWT expiration seconds must be positive");
        }

        SecretKey secretKey = new SecretKeySpec(secretBytes, HMAC_ALGORITHM);
        JWKSource<SecurityContext> jwkSource = new ImmutableSecret<>(secretKey);
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(secretKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        JwtTimestampValidator timestampValidator = new JwtTimestampValidator(Duration.ZERO);
        timestampValidator.setClock(clock);
        OAuth2TokenValidator<Jwt> strictExpiryValidator = token -> {
            Instant expiresAt = token.getExpiresAt();
            if (expiresAt == null || !Instant.now(clock).isBefore(expiresAt)) {
                return OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_token", "JWT token is expired", null));
            }
            return OAuth2TokenValidatorResult.success();
        };
        decoder.setJwtValidator(
                new DelegatingOAuth2TokenValidator<>(timestampValidator, strictExpiryValidator));

        this.clock = clock;
        this.expirationSeconds = configuredExpiration;
        this.jwtEncoder = new NimbusJwtEncoder(jwkSource);
        this.jwtDecoder = decoder;
    }

    @Override
    public String generateToken(User user) {
        if (user == null || user.id() == null || user.id() <= 0) {
            throw new DomainValidationException("Cannot generate JWT for null or unpersisted user");
        }
        Instant issuedAt = Instant.now(clock);
        Instant expiresAt = issuedAt.plusSeconds(expirationSeconds);

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(Long.toString(user.id()))
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .claim(CLAIM_EMAIL, user.email())
                .claim(CLAIM_PROVIDER, user.isProvider())
                .claim(CLAIM_CUSTOMER, user.isCustomer())
                .build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    @Override
    public AuthenticatedUser validateAndExtract(String token) {
        if (token == null || token.isBlank()) {
            throw new UnauthorizedOperationException("JWT bearer token must not be blank");
        }
        try {
            Jwt jwt = jwtDecoder.decode(token);
            return extractPrincipal(jwt);
        } catch (JwtException | DomainValidationException | NumberFormatException ex) {
            throw new UnauthorizedOperationException("Invalid or expired JWT bearer token");
        }
    }

    @Override
    public long expirationSeconds() {
        return expirationSeconds;
    }

    JwtDecoder jwtDecoder() {
        return jwtDecoder;
    }

    AbstractAuthenticationToken toAuthentication(Jwt jwt) {
        AuthenticatedUser principal = extractPrincipal(jwt);
        List<GrantedAuthority> authorities = new ArrayList<>(2);
        if (principal.provider()) {
            authorities.add(new SimpleGrantedAuthority("ROLE_PROVIDER"));
        }
        if (principal.customer()) {
            authorities.add(new SimpleGrantedAuthority("ROLE_CUSTOMER"));
        }
        return new UsernamePasswordAuthenticationToken(principal, jwt.getTokenValue(), authorities);
    }

    private AuthenticatedUser extractPrincipal(Jwt jwt) {
        String subject = jwt.getSubject();
        if (subject == null || subject.isBlank()) {
            throw new JwtException("JWT subject claim is missing");
        }
        long userId;
        try {
            userId = Long.parseLong(subject);
        } catch (NumberFormatException ex) {
            throw new JwtException("JWT subject claim is not a valid user id", ex);
        }
        String email = jwt.getClaimAsString(CLAIM_EMAIL);
        Boolean provider = jwt.getClaimAsBoolean(CLAIM_PROVIDER);
        Boolean customer = jwt.getClaimAsBoolean(CLAIM_CUSTOMER);
        if (email == null || email.isBlank() || provider == null || customer == null) {
            throw new JwtException("JWT capability or email claims are incomplete");
        }
        return new AuthenticatedUser(userId, email, provider, customer);
    }
}

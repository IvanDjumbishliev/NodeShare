package com.nodeshare.infrastructure.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Typed configuration properties bound to {@code nodeshare.security.jwt.*}.
 *
 * @param secret HMAC-SHA256 signing secret (must be at least 32 UTF-8 bytes)
 * @param expirationSeconds token validity duration in seconds
 */
@ConfigurationProperties(prefix = "nodeshare.security.jwt")
public record JwtProperties(String secret, long expirationSeconds) {
}

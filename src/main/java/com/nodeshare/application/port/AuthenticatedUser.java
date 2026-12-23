package com.nodeshare.application.port;

import com.nodeshare.domain.exception.DomainValidationException;

/**
 * Immutable authenticated principal extracted from a verified bearer token.
 *
 * @param userId the persistent user identifier
 * @param email the normalized user e-mail address
 * @param provider whether the user holds provider capability
 * @param customer whether the user holds customer capability
 */
public record AuthenticatedUser(Long userId, String email, boolean provider, boolean customer) {

    public AuthenticatedUser {
        if (userId == null || userId <= 0) {
            throw new DomainValidationException("Authenticated user id must be positive");
        }
        if (email == null || email.isBlank()) {
            throw new DomainValidationException("Authenticated user email must not be blank");
        }
    }
}

package com.nodeshare.application.port;

import com.nodeshare.domain.model.User;

/**
 * Outbound port for issuing and validating stateless authentication tokens.
 */
public interface TokenProvider {

    /**
     * Generates a signed bearer token for a persisted user.
     *
     * @param user the authenticated user
     * @return the compact serialized JWT string
     */
    String generateToken(User user);

    /**
     * Validates a compact JWT string and extracts its authenticated principal.
     *
     * @param token the compact JWT string
     * @return the verified authenticated principal
     */
    AuthenticatedUser validateAndExtract(String token);

    /**
     * Returns the configured token lifetime in seconds.
     *
     * @return token TTL in seconds
     */
    long expirationSeconds();
}

package com.nodeshare.application.port;

/**
 * Outbound port for one-way password hashing and verification.
 */
public interface PasswordHasher {

    /**
     * Hashes a raw plain-text password.
     *
     * @param rawPassword the plain-text password
     * @return the encoded password hash
     */
    String hash(String rawPassword);

    /**
     * Verifies a plain-text password against a stored password hash.
     *
     * @param rawPassword the candidate plain-text password
     * @param encodedHash the stored password hash
     * @return {@code true} if the password matches the stored hash
     */
    boolean matches(String rawPassword, String encodedHash);
}

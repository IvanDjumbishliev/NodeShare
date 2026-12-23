package com.nodeshare.infrastructure.security;

import com.nodeshare.application.port.PasswordHasher;
import com.nodeshare.domain.exception.DomainValidationException;
import java.nio.charset.StandardCharsets;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * BCrypt-backed implementation of {@link PasswordHasher}.
 */
@Component
public class BcryptPasswordHasher implements PasswordHasher {

    private static final int DEFAULT_STRENGTH = 10;
    private static final int MAX_PASSWORD_BYTES = 72;

    private final BCryptPasswordEncoder encoder;

    public BcryptPasswordHasher() {
        this.encoder = new BCryptPasswordEncoder(DEFAULT_STRENGTH);
    }

    @Override
    public String hash(String rawPassword) {
        if (rawPassword == null || rawPassword.isBlank()) {
            throw new DomainValidationException("Password must not be blank");
        }
        if (rawPassword.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new DomainValidationException(
                    "Password must not exceed " + MAX_PASSWORD_BYTES + " UTF-8 bytes");
        }
        return encoder.encode(rawPassword);
    }

    @Override
    public boolean matches(String rawPassword, String encodedHash) {
        if (rawPassword == null || rawPassword.isBlank() || encodedHash == null || encodedHash.isBlank()) {
            return false;
        }
        if (rawPassword.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            return false;
        }
        return encoder.matches(rawPassword, encodedHash);
    }
}

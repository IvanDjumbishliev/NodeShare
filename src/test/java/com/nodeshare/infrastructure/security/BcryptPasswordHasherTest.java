package com.nodeshare.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.nodeshare.domain.exception.DomainValidationException;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link BcryptPasswordHasher}.
 */
class BcryptPasswordHasherTest {

    private final BcryptPasswordHasher hasher = new BcryptPasswordHasher();

    @Test
    void hashesWithRandomSaltAndVerifiesMatchingPassword() {
        String firstHash = hasher.hash("S3cureP@ssw0rd!");
        String secondHash = hasher.hash("S3cureP@ssw0rd!");

        assertThat(firstHash).startsWith("$2a$10$").isNotEqualTo(secondHash);
        assertThat(hasher.matches("S3cureP@ssw0rd!", firstHash)).isTrue();
        assertThat(hasher.matches("S3cureP@ssw0rd!", secondHash)).isTrue();
        assertThat(hasher.matches("WrongPassword", firstHash)).isFalse();
    }

    @Test
    void rejectsBlankOrOversizedPasswordsAndHandlesInvalidMatchInputsSafely() {
        String boundary72 = "a".repeat(72);
        String oversized73 = "a".repeat(73);

        String validBoundaryHash = hasher.hash(boundary72);
        assertThat(hasher.matches(boundary72, validBoundaryHash)).isTrue();
        assertThat(hasher.matches(oversized73, validBoundaryHash)).isFalse();
        assertThat(hasher.matches(null, validBoundaryHash)).isFalse();
        assertThat(hasher.matches("   ", validBoundaryHash)).isFalse();
        assertThat(hasher.matches("S3cureP@ssw0rd!", null)).isFalse();
        assertThat(hasher.matches("S3cureP@ssw0rd!", "   ")).isFalse();

        assertThrows(DomainValidationException.class, () -> hasher.hash(null));
        assertThrows(DomainValidationException.class, () -> hasher.hash("   "));
        assertThrows(DomainValidationException.class, () -> hasher.hash(oversized73));
    }
}

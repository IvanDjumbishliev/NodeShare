package com.nodeshare.domain.model;

import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.exception.InsufficientBalanceException;
import com.nodeshare.domain.exception.UnauthorizedOperationException;
import java.math.BigDecimal;
import java.util.Locale;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserDomainTest {

    @Test
    void normalizeEmailTrimsWhitespaceAndLowercasesWithRootLocale() {
        Locale previousDefault = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            String normalized = User.normalizeEmail("  ADMIN.INFO@NODESHARE.IO  ");
            assertEquals("admin.info@nodeshare.io", normalized);
        } finally {
            Locale.setDefault(previousDefault);
        }
    }

    @Test
    void normalizeEmailAcceptsExact254CharsWithoutRegexAndRejectsNullBlankOr255Chars() {
        String exactBoundaryEmail = "u".repeat(User.MAX_EMAIL_LENGTH);
        String overBoundaryEmail = "u".repeat(User.MAX_EMAIL_LENGTH + 1);

        assertEquals(exactBoundaryEmail, User.normalizeEmail("  " + exactBoundaryEmail + "  "));
        assertThrows(DomainValidationException.class, () -> User.normalizeEmail(null));
        assertThrows(DomainValidationException.class, () -> User.normalizeEmail(""));
        assertThrows(DomainValidationException.class, () -> User.normalizeEmail("   \t  "));
        assertThrows(DomainValidationException.class, () -> User.normalizeEmail(overBoundaryEmail));
    }

    @Test
    void registerAcceptsExact255CharPasswordHashAndRejectsNullBlankOr256Chars() {
        String exactBoundaryHash = "h".repeat(User.MAX_PASSWORD_HASH_LENGTH);
        String overBoundaryHash = "h".repeat(User.MAX_PASSWORD_HASH_LENGTH + 1);

        User user = User.register("user@nodeshare.io", exactBoundaryHash);

        assertEquals(exactBoundaryHash, user.passwordHash());
        assertThrows(
                DomainValidationException.class,
                () -> User.register("user@nodeshare.io", null));
        assertThrows(
                DomainValidationException.class,
                () -> User.register("user@nodeshare.io", ""));
        assertThrows(
                DomainValidationException.class,
                () -> User.register("user@nodeshare.io", "   "));
        assertThrows(
                DomainValidationException.class,
                () -> User.register("user@nodeshare.io", overBoundaryHash));
    }

    @Test
    void twoArgRegisterDefaultsToZeroBalanceWithScaleTwoAndBothCapabilities() {
        User user = User.register("  Provider@NodeShare.io ", "hashed-secret");

        assertNull(user.id());
        assertEquals("provider@nodeshare.io", user.email());
        assertEquals(new BigDecimal("0.00"), user.virtualBalance());
        assertTrue(user.isProvider());
        assertTrue(user.isCustomer());
    }

    @Test
    void registerValidatesVirtualBalanceBoundariesAndDecimalScale() {
        User maxBalanceUser = User.register("max@nodeshare.io", "hashed-secret", User.MAX_BALANCE);
        User scaledUser = User.register("scaled@nodeshare.io", "hashed-secret", new BigDecimal("15.5"));

        assertEquals(new BigDecimal("999999999999.99"), maxBalanceUser.virtualBalance());
        assertEquals(new BigDecimal("15.50"), scaledUser.virtualBalance());

        assertThrows(
                DomainValidationException.class,
                () -> User.register("user@nodeshare.io", "hashed-secret", null));
        assertThrows(
                DomainValidationException.class,
                () -> User.register("user@nodeshare.io", "hashed-secret", new BigDecimal("-0.01")));
        assertThrows(
                DomainValidationException.class,
                () -> User.register(
                        "user@nodeshare.io",
                        "hashed-secret",
                        new BigDecimal("1000000000000.00")));
        assertThrows(
                DomainValidationException.class,
                () -> User.register("user@nodeshare.io", "hashed-secret", new BigDecimal("1.005")));
    }

    @Test
    void registerPreservesExplicitProviderAndCustomerCapabilityOverrides() {
        User providerOnly = User.register(
                "provider@nodeshare.io",
                "hashed-secret",
                BigDecimal.TEN,
                true,
                false);
        User customerOnly = User.register(
                "customer@nodeshare.io",
                "hashed-secret",
                BigDecimal.TEN,
                false,
                true);

        assertTrue(providerOnly.isProvider());
        assertFalse(providerOnly.isCustomer());
        assertFalse(customerOnly.isProvider());
        assertTrue(customerOnly.isCustomer());
    }

    @Test
    void reconstituteAcceptsPositiveIdAndRejectsNullZeroOrNegativeId() {
        User reconstituted = User.reconstitute(
                42L,
                "USER@nodeshare.io",
                "hashed-secret",
                new BigDecimal("50.25"),
                true,
                false);

        assertEquals(42L, reconstituted.id());
        assertEquals("user@nodeshare.io", reconstituted.email());
        assertEquals(new BigDecimal("50.25"), reconstituted.virtualBalance());
        assertTrue(reconstituted.isProvider());
        assertFalse(reconstituted.isCustomer());

        assertThrows(
                DomainValidationException.class,
                () -> User.reconstitute(null, "a@b.io", "hash", BigDecimal.ZERO, true, true));
        assertThrows(
                DomainValidationException.class,
                () -> User.reconstitute(0L, "a@b.io", "hash", BigDecimal.ZERO, true, true));
        assertThrows(
                DomainValidationException.class,
                () -> User.reconstitute(-1L, "a@b.io", "hash", BigDecimal.ZERO, true, true));
    }

    @Test
    void debitSubtractsPartialZeroAndExactFullBalance() {
        User user = User.register("customer@nodeshare.io", "hashed-secret", new BigDecimal("100.00"));

        user.debit(new BigDecimal("35.25"));
        assertEquals(new BigDecimal("64.75"), user.virtualBalance());

        user.debit(new BigDecimal("0.00"));
        assertEquals(new BigDecimal("64.75"), user.virtualBalance());

        user.debit(new BigDecimal("64.75"));
        assertEquals(new BigDecimal("0.00"), user.virtualBalance());
    }

    @Test
    void debitThrowsInsufficientBalanceAndPreservesBalanceWhenAmountExceedsFunds() {
        User user = User.register("customer@nodeshare.io", "hashed-secret", new BigDecimal("10.00"));

        assertThrows(
                InsufficientBalanceException.class,
                () -> user.debit(new BigDecimal("10.01")));
        assertEquals(new BigDecimal("10.00"), user.virtualBalance());
    }

    @Test
    void debitRejectsNullNegativeExcessiveScaleOrAboveMaxAmount() {
        User user = User.register("customer@nodeshare.io", "hashed-secret", User.MAX_BALANCE);

        assertThrows(DomainValidationException.class, () -> user.debit(null));
        assertThrows(DomainValidationException.class, () -> user.debit(new BigDecimal("-0.01")));
        assertThrows(DomainValidationException.class, () -> user.debit(new BigDecimal("1.005")));
        assertThrows(
                DomainValidationException.class,
                () -> user.debit(new BigDecimal("1000000000000.00")));
    }

    @Test
    void capabilityGuardsPassWhenEnabledAndThrowUnauthorizedWhenDisabled() {
        User providerOnly = User.register(
                "provider@nodeshare.io",
                "hashed-secret",
                BigDecimal.ZERO,
                true,
                false);
        User customerOnly = User.register(
                "customer@nodeshare.io",
                "hashed-secret",
                BigDecimal.ZERO,
                false,
                true);

        assertDoesNotThrow(providerOnly::requireProviderCapability);
        assertThrows(UnauthorizedOperationException.class, providerOnly::requireCustomerCapability);

        assertDoesNotThrow(customerOnly::requireCustomerCapability);
        assertThrows(UnauthorizedOperationException.class, customerOnly::requireProviderCapability);
    }

    @Test
    void toStringOmitsPasswordHash() {
        String sensitiveHash = "$2a$12$superSecretPasswordHashValue";
        User user = User.reconstitute(
                7L,
                "safe@nodeshare.io",
                sensitiveHash,
                new BigDecimal("25.00"),
                true,
                true);

        String representation = user.toString();

        assertFalse(representation.contains(sensitiveHash));
        assertTrue(representation.contains("safe@nodeshare.io"));
    }
}

package com.nodeshare.domain.model;

import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.exception.InsufficientBalanceException;
import com.nodeshare.domain.exception.UnauthorizedOperationException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

/**
 * A platform user who may act as a node provider, a customer, or both, and who holds a virtual balance.
 */
public final class User {

    /** Maximum length of a normalized e-mail address. */
    public static final int MAX_EMAIL_LENGTH = 254;

    /** Maximum length of a stored password hash. */
    public static final int MAX_PASSWORD_HASH_LENGTH = 255;

    /** Number of decimal places of monetary amounts. */
    public static final int BALANCE_SCALE = 2;

    /** Largest monetary amount that fits a {@code NUMERIC(14,2)} column. */
    public static final BigDecimal MAX_BALANCE = new BigDecimal("999999999999.99");

    private final Long id;

    private final String email;

    private final String passwordHash;

    private BigDecimal virtualBalance;

    private final boolean provider;

    private final boolean customer;

    private User(
            Long id,
            String email,
            String passwordHash,
            BigDecimal virtualBalance,
            boolean provider,
            boolean customer) {
        this.id = id;
        this.email = normalizeEmail(email);
        this.passwordHash = requirePasswordHash(passwordHash);
        this.virtualBalance = normalizeBalance(virtualBalance, "Virtual balance");
        this.provider = provider;
        this.customer = customer;
    }

    /**
     * Normalizes an e-mail address by trimming it and lower-casing it with {@link Locale#ROOT}.
     *
     * @param rawEmail the e-mail address as entered
     * @return the normalized e-mail address
     * @throws DomainValidationException if the address is {@code null}, blank or longer than
     *         {@link #MAX_EMAIL_LENGTH}
     */
    public static String normalizeEmail(String rawEmail) {
        if (rawEmail == null) {
            throw new DomainValidationException("Email must not be null");
        }
        String normalizedEmail = rawEmail.trim().toLowerCase(Locale.ROOT);
        if (normalizedEmail.isEmpty()) {
            throw new DomainValidationException("Email must not be blank");
        }
        if (normalizedEmail.length() > MAX_EMAIL_LENGTH) {
            throw new DomainValidationException("Email must not exceed " + MAX_EMAIL_LENGTH + " characters");
        }
        return normalizedEmail;
    }

    /**
     * Registers a new user with a zero balance who is both provider and customer.
     *
     * @param email the e-mail address
     * @param passwordHash the already hashed password
     * @return the new, not yet persisted user
     */
    public static User register(String email, String passwordHash) {
        return register(email, passwordHash, BigDecimal.ZERO);
    }

    /**
     * Registers a new user who is both provider and customer.
     *
     * @param email the e-mail address
     * @param passwordHash the already hashed password
     * @param initialBalance the starting virtual balance
     * @return the new, not yet persisted user
     */
    public static User register(String email, String passwordHash, BigDecimal initialBalance) {
        return register(email, passwordHash, initialBalance, true, true);
    }

    /**
     * Registers a new user.
     *
     * @param email the e-mail address
     * @param passwordHash the already hashed password
     * @param initialBalance the starting virtual balance
     * @param provider whether the user may provide nodes
     * @param customer whether the user may rent resources
     * @return the new, not yet persisted user
     */
    public static User register(
            String email,
            String passwordHash,
            BigDecimal initialBalance,
            boolean provider,
            boolean customer) {
        return new User(null, email, passwordHash, initialBalance, provider, customer);
    }

    /**
     * Rebuilds a persisted user.
     *
     * @param id the persistent identifier, must be positive
     * @param email the e-mail address
     * @param passwordHash the already hashed password
     * @param virtualBalance the current virtual balance
     * @param provider whether the user may provide nodes
     * @param customer whether the user may rent resources
     * @return the reconstituted user
     * @throws DomainValidationException if the identifier is not positive or any value is invalid
     */
    public static User reconstitute(
            Long id,
            String email,
            String passwordHash,
            BigDecimal virtualBalance,
            boolean provider,
            boolean customer) {
        if (id == null || id <= 0) {
            throw new DomainValidationException("User id must be positive");
        }
        return new User(id, email, passwordHash, virtualBalance, provider, customer);
    }

    /**
     * Validates a monetary amount and normalizes it to {@link #BALANCE_SCALE} decimal places.
     *
     * @param amount the amount to validate
     * @param fieldName the name of the validated field, used in the error message
     * @return the amount scaled to {@link #BALANCE_SCALE}
     * @throws DomainValidationException if the amount is {@code null}, negative, above {@link #MAX_BALANCE} or has
     *         more than {@link #BALANCE_SCALE} significant decimal places
     */
    static BigDecimal normalizeBalance(BigDecimal amount, String fieldName) {
        if (amount == null) {
            throw new DomainValidationException(fieldName + " must not be null");
        }
        if (amount.signum() < 0 || amount.compareTo(MAX_BALANCE) > 0) {
            throw new DomainValidationException(fieldName + " must be between 0 and " + MAX_BALANCE);
        }
        try {
            return amount.setScale(BALANCE_SCALE, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException scaleViolation) {
            throw new DomainValidationException(
                    fieldName + " must have at most " + BALANCE_SCALE + " decimal places", scaleViolation);
        }
    }

    private static String requirePasswordHash(String passwordHash) {
        if (passwordHash == null || passwordHash.isBlank()) {
            throw new DomainValidationException("Password hash must not be blank");
        }
        if (passwordHash.length() > MAX_PASSWORD_HASH_LENGTH) {
            throw new DomainValidationException(
                    "Password hash must not exceed " + MAX_PASSWORD_HASH_LENGTH + " characters");
        }
        return passwordHash;
    }

    /**
     * Subtracts an amount from the virtual balance.
     *
     * @param amount the amount to debit, between zero and {@link #MAX_BALANCE} with at most two decimal places
     * @throws DomainValidationException if the amount is invalid
     * @throws InsufficientBalanceException if the balance is smaller than the amount
     */
    public void debit(BigDecimal amount) {
        BigDecimal normalizedAmount = normalizeBalance(amount, "Debit amount");
        if (virtualBalance.compareTo(normalizedAmount) < 0) {
            throw new InsufficientBalanceException(
                    "Balance " + virtualBalance + " is insufficient for debit of " + normalizedAmount);
        }
        virtualBalance = virtualBalance.subtract(normalizedAmount);
    }

    /**
     * Ensures that this user may provide nodes.
     *
     * @throws UnauthorizedOperationException if the user is not a provider
     */
    public void requireProviderCapability() {
        if (!provider) {
            throw new UnauthorizedOperationException("User is not allowed to act as a provider");
        }
    }

    /**
     * Ensures that this user may rent resources.
     *
     * @throws UnauthorizedOperationException if the user is not a customer
     */
    public void requireCustomerCapability() {
        if (!customer) {
            throw new UnauthorizedOperationException("User is not allowed to act as a customer");
        }
    }

    /**
     * Returns the persistent identifier.
     *
     * @return the identifier, or {@code null} if the user is not persisted yet
     */
    public Long id() {
        return id;
    }

    /**
     * Returns the normalized e-mail address.
     *
     * @return the e-mail address
     */
    public String email() {
        return email;
    }

    /**
     * Returns the password hash.
     *
     * @return the password hash
     */
    public String passwordHash() {
        return passwordHash;
    }

    /**
     * Returns the current virtual balance.
     *
     * @return the balance with {@link #BALANCE_SCALE} decimal places
     */
    public BigDecimal virtualBalance() {
        return virtualBalance;
    }

    /**
     * Tells whether the user may provide nodes.
     *
     * @return {@code true} if the user is a provider
     */
    public boolean isProvider() {
        return provider;
    }

    /**
     * Tells whether the user may rent resources.
     *
     * @return {@code true} if the user is a customer
     */
    public boolean isCustomer() {
        return customer;
    }

    /**
     * Describes the user without exposing the password hash.
     *
     * @return a textual description of the user
     */
    @Override
    public String toString() {
        return "User[id=" + id
                + ", email=" + email
                + ", virtualBalance=" + virtualBalance
                + ", provider=" + provider
                + ", customer=" + customer + "]";
    }
}

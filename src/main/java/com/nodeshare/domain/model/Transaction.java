package com.nodeshare.domain.model;

import com.nodeshare.domain.exception.DomainValidationException;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * An immutable financial record created when a rental is charged.
 */
public final class Transaction {

    private final Long id;

    private final Long rentalId;

    private final BigDecimal amount;

    private final TransactionType type;

    private final Instant createdAt;

    private Transaction(Long id, Long rentalId, BigDecimal amount, TransactionType type, Instant createdAt) {
        if (rentalId == null || rentalId <= 0) {
            throw new DomainValidationException("Transaction rental id must be positive");
        }
        if (type == null) {
            throw new DomainValidationException("Transaction type must not be null");
        }
        if (createdAt == null) {
            throw new DomainValidationException("Transaction creation time must not be null");
        }
        this.id = id;
        this.rentalId = rentalId;
        this.amount = User.normalizeBalance(amount, "Transaction amount");
        this.type = type;
        this.createdAt = createdAt;
    }

    /**
     * Creates a new charge transaction.
     *
     * @param rentalId the identifier of the charged rental
     * @param amount the charged amount
     * @param createdAt the time of the charge
     * @return the new, not yet persisted transaction
     * @throws DomainValidationException if any value is invalid
     */
    public static Transaction charge(Long rentalId, BigDecimal amount, Instant createdAt) {
        return new Transaction(null, rentalId, amount, TransactionType.CHARGE, createdAt);
    }

    /**
     * Rebuilds a persisted transaction.
     *
     * @param id the persistent identifier, must be positive
     * @param rentalId the identifier of the related rental
     * @param amount the transaction amount
     * @param type the transaction type
     * @param createdAt the creation time
     * @return the reconstituted transaction
     * @throws DomainValidationException if the identifier is not positive or any value is invalid
     */
    public static Transaction reconstitute(
            Long id,
            Long rentalId,
            BigDecimal amount,
            TransactionType type,
            Instant createdAt) {
        if (id == null || id <= 0) {
            throw new DomainValidationException("Transaction id must be positive");
        }
        return new Transaction(id, rentalId, amount, type, createdAt);
    }

    /**
     * Returns the persistent identifier.
     *
     * @return the identifier, or {@code null} if the transaction is not persisted yet
     */
    public Long id() {
        return id;
    }

    /**
     * Returns the related rental identifier.
     *
     * @return the rental identifier
     */
    public Long rentalId() {
        return rentalId;
    }

    /**
     * Returns the amount.
     *
     * @return the amount with {@link User#BALANCE_SCALE} decimal places
     */
    public BigDecimal amount() {
        return amount;
    }

    /**
     * Returns the transaction type.
     *
     * @return the type
     */
    public TransactionType type() {
        return type;
    }

    /**
     * Returns the creation time.
     *
     * @return the creation time
     */
    public Instant createdAt() {
        return createdAt;
    }

    @Override
    public String toString() {
        return "Transaction[id=" + id + ", rentalId=" + rentalId + ", amount=" + amount + ", type=" + type
                + ", createdAt=" + createdAt + "]";
    }
}

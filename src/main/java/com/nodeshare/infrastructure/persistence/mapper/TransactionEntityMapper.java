package com.nodeshare.infrastructure.persistence.mapper;

import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.model.Transaction;
import com.nodeshare.infrastructure.persistence.entity.RentalEntity;
import com.nodeshare.infrastructure.persistence.entity.TransactionEntity;
import org.springframework.stereotype.Component;

/**
 * Maps between pure {@link Transaction} domain records and {@link TransactionEntity} JPA records.
 */
@Component
public final class TransactionEntityMapper {

    public TransactionEntityMapper() {
    }

    public TransactionEntity toEntity(Transaction transaction, RentalEntity rentalReference) {
        if (transaction == null || rentalReference == null) {
            throw new DomainValidationException("Transaction and rental reference must not be null");
        }
        TransactionEntity entity = new TransactionEntity();
        entity.setId(transaction.id());
        copyToEntity(transaction, rentalReference, entity);
        return entity;
    }

    public void copyToEntity(
            Transaction transaction,
            RentalEntity rentalReference,
            TransactionEntity target) {
        if (transaction == null || rentalReference == null || target == null) {
            throw new DomainValidationException("Transaction, rental reference, and target entity must not be null");
        }
        target.setRental(rentalReference);
        target.setAmount(transaction.amount());
        target.setType(transaction.type());
        target.setCreatedAt(transaction.createdAt());
    }

    public Transaction toDomain(TransactionEntity entity) {
        if (entity == null || entity.getRental() == null) {
            throw new DomainValidationException("TransactionEntity and its rental must not be null");
        }
        return Transaction.reconstitute(
                entity.getId(),
                entity.getRental().getId(),
                entity.getAmount(),
                entity.getType(),
                entity.getCreatedAt());
    }
}

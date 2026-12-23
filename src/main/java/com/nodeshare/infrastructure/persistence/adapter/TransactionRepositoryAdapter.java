package com.nodeshare.infrastructure.persistence.adapter;

import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.exception.DuplicateResourceException;
import com.nodeshare.domain.model.Transaction;
import com.nodeshare.domain.model.TransactionType;
import com.nodeshare.domain.repository.TransactionRepository;
import com.nodeshare.infrastructure.persistence.entity.RentalEntity;
import com.nodeshare.infrastructure.persistence.entity.TransactionEntity;
import com.nodeshare.infrastructure.persistence.mapper.TransactionEntityMapper;
import com.nodeshare.infrastructure.persistence.repository.JpaTransactionRepository;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * JPA-backed adapter implementing the {@link TransactionRepository} domain port.
 */
@Repository
@Transactional(readOnly = true)
public class TransactionRepositoryAdapter implements TransactionRepository {

    private final JpaTransactionRepository jpaTransactionRepository;
    private final TransactionEntityMapper mapper;
    private final EntityManager entityManager;

    public TransactionRepositoryAdapter(
            JpaTransactionRepository jpaTransactionRepository,
            TransactionEntityMapper mapper,
            EntityManager entityManager) {
        this.jpaTransactionRepository = jpaTransactionRepository;
        this.mapper = mapper;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public Transaction save(Transaction transaction) {
        if (transaction == null) {
            throw new DomainValidationException("Transaction must not be null");
        }
        RentalEntity rentalRef = entityManager.getReference(RentalEntity.class, transaction.rentalId());
        try {
            TransactionEntity saved = jpaTransactionRepository.saveAndFlush(
                    mapper.toEntity(transaction, rentalRef));
            return mapper.toDomain(saved);
        } catch (DataIntegrityViolationException failure) {
            if (PersistenceSupport.violatesUniqueConstraint(failure, "uq_transactions_rental_type")) {
                throw new DuplicateResourceException("A charge already exists for this rental");
            }
            throw failure;
        }
    }

    @Override
    public Optional<Transaction> findById(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        return jpaTransactionRepository.findById(id).map(mapper::toDomain);
    }

    @Override
    public Optional<Transaction> findByRentalIdAndType(Long rentalId, TransactionType type) {
        if (rentalId == null || type == null) {
            return Optional.empty();
        }
        return jpaTransactionRepository.findByRentalIdAndType(rentalId, type).map(mapper::toDomain);
    }

    @Override
    public List<Transaction> findByRentalId(Long rentalId) {
        if (rentalId == null) {
            return List.of();
        }
        return jpaTransactionRepository.findByRentalIdOrderByCreatedAtDescIdDesc(rentalId).stream()
                .map(mapper::toDomain)
                .toList();
    }

    @Override
    public List<Transaction> findByCustomerId(Long customerId) {
        if (customerId == null) {
            return List.of();
        }
        return jpaTransactionRepository.findByCustomerIdOrderByCreatedAtDesc(customerId).stream()
                .map(mapper::toDomain)
                .toList();
    }
}

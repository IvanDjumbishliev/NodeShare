package com.nodeshare.infrastructure.persistence.repository;

import com.nodeshare.domain.model.TransactionType;
import com.nodeshare.infrastructure.persistence.entity.TransactionEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Spring Data JPA repository for {@link TransactionEntity} records.
 */
public interface JpaTransactionRepository extends JpaRepository<TransactionEntity, Long> {

    Optional<TransactionEntity> findByRentalIdAndType(Long rentalId, TransactionType type);

    List<TransactionEntity> findByRentalIdOrderByCreatedAtDescIdDesc(Long rentalId);

    @Query("""
            SELECT t
            FROM TransactionEntity t
            WHERE t.rental.customer.id = :customerId
            ORDER BY t.createdAt DESC, t.id DESC
            """)
    List<TransactionEntity> findByCustomerIdOrderByCreatedAtDesc(@Param("customerId") Long customerId);
}

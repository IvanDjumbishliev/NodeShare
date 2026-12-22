package com.nodeshare.domain.repository;

import com.nodeshare.domain.model.Transaction;
import com.nodeshare.domain.model.TransactionType;
import java.util.List;
import java.util.Optional;

/**
 * Persistence port for {@link Transaction} records.
 */
public interface TransactionRepository {

    /**
     * Inserts or updates a transaction.
     *
     * @param transaction the transaction to persist
     * @return the persisted transaction, including its generated identifier
     */
    Transaction save(Transaction transaction);

    /**
     * Finds a transaction by identifier.
     *
     * @param id the transaction identifier
     * @return the transaction, or empty if none exists
     */
    Optional<Transaction> findById(Long id);

    /**
     * Finds the transaction of a given type for a rental.
     *
     * @param rentalId the rental identifier
     * @param type the transaction type
     * @return the transaction, or empty if none exists
     */
    Optional<Transaction> findByRentalIdAndType(Long rentalId, TransactionType type);

    /**
     * Finds all transactions of a rental.
     *
     * @param rentalId the rental identifier
     * @return the transactions of the rental, possibly empty
     */
    List<Transaction> findByRentalId(Long rentalId);

    /**
     * Finds all transactions of the rentals of a customer.
     *
     * @param customerId the customer identifier
     * @return the transactions of the customer, possibly empty
     */
    List<Transaction> findByCustomerId(Long customerId);
}

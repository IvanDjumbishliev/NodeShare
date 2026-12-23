package com.nodeshare.domain.repository;

import com.nodeshare.domain.model.Rental;
import com.nodeshare.domain.model.ResourceVector;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Persistence port for {@link Rental} aggregates.
 */
public interface RentalRepository {

    /**
     * Inserts or updates a rental.
     *
     * @param rental the rental to persist
     * @return the persisted rental, including its generated identifier
     */
    Rental save(Rental rental);

    /**
     * Finds a rental by identifier.
     *
     * @param id the rental identifier
     * @return the rental, or empty if none exists
     */
    Optional<Rental> findById(Long id);

    /**
     * Finds a rental by identifier and locks the row for the rest of the caller's active transaction.
     * Reloads committed state even if the row was read earlier in the transaction.
     *
     * @param id the rental identifier
     * @return the locked rental, or empty if none exists
     */
    Optional<Rental> findByIdForUpdate(Long id);

    /**
     * Finds the identifier of the node a rental is placed on, without loading the rental itself.
     *
     * @param rentalId the rental identifier
     * @return the node identifier, or empty if the rental does not exist
     */
    Optional<Long> findNodeIdByRentalId(Long rentalId);

    /**
     * Finds all rentals of a customer.
     *
     * @param customerId the customer identifier
     * @return the rentals of the customer, possibly empty
     */
    List<Rental> findByCustomerId(Long customerId);

    /**
     * Finds all rentals placed on a node.
     *
     * @param nodeId the node identifier
     * @return the rentals on the node, possibly empty
     */
    List<Rental> findByNodeId(Long nodeId);

    /**
     * Sums the resources held by ACTIVE rentals on a node. Available capacity is the node total minus this sum, as
     * specified in {@code NodeShare_Database_Design.pdf} (p. 6, "Capacity and authorization").
     *
     * @param nodeId the node identifier
     * @return the total allocated resources, {@link ResourceVector#ZERO} if nothing is allocated
     */
    ResourceVector sumActiveAllocationsByNodeId(Long nodeId);

    /**
     * Sums the resources held by active rentals for several nodes at once.
     *
     * @param nodeIds the node identifiers
     * @return the total allocated resources per node; nodes without active rentals may be absent
     */
    Map<Long, ResourceVector> sumActiveAllocationsByNodeIds(Collection<Long> nodeIds);

    /**
     * Finds the identifiers of active rentals whose expiry time is not after the given instant.
     *
     * @param now the reference time
     * @return the identifiers of overdue active rentals, possibly empty
     */
    List<Long> findOverdueActiveRentalIds(Instant now);
}

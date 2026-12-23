package com.nodeshare.domain.repository;

import com.nodeshare.domain.model.Node;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Persistence port for {@link Node} aggregates.
 */
public interface NodeRepository {

    /**
     * Inserts or updates a node.
     *
     * @param node the node to persist
     * @return the persisted node, including its generated identifier
     */
    Node save(Node node);

    /**
     * Finds a node by identifier.
     *
     * @param id the node identifier
     * @return the node, or empty if none exists
     */
    Optional<Node> findById(Long id);

    /**
     * Finds a node by identifier and locks the row for the rest of the caller's active transaction.
     * Reloads committed state even if the row was read earlier in the transaction.
     *
     * @param id the node identifier
     * @return the locked node, or empty if none exists
     */
    Optional<Node> findByIdForUpdate(Long id);

    /**
     * Finds all nodes owned by a provider.
     *
     * @param ownerId the provider identifier
     * @return the owned nodes, possibly empty
     */
    List<Node> findByOwnerId(Long ownerId);

    /**
     * Finds all nodes whose identifier is contained in the given collection.
     *
     * @param ids the node identifiers
     * @return the matching nodes, possibly empty
     */
    List<Node> findAllByIdIn(Collection<Long> ids);
}

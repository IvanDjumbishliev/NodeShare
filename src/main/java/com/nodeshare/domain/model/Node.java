package com.nodeshare.domain.model;

import com.nodeshare.domain.exception.DomainValidationException;
import com.nodeshare.domain.exception.InsufficientCapacityException;
import com.nodeshare.domain.exception.UnauthorizedOperationException;

/**
 * A provider's machine with a total resource capacity, an availability status and an optimistic-locking version.
 */
public final class Node {

    private static final long INITIAL_VERSION = 0L;

    private final Long id;

    private final Long ownerId;

    private ResourceVector capacity;

    private NodeStatus status;

    private final long version;

    private Node(Long id, Long ownerId, ResourceVector capacity, NodeStatus status, long version) {
        if (ownerId == null || ownerId <= 0) {
            throw new DomainValidationException("Node owner id must be positive");
        }
        if (capacity == null) {
            throw new DomainValidationException("Node capacity must not be null");
        }
        if (status == null) {
            throw new DomainValidationException("Node status must not be null");
        }
        if (version < 0) {
            throw new DomainValidationException("Node version must not be negative");
        }
        this.id = id;
        this.ownerId = ownerId;
        this.capacity = capacity;
        this.status = status;
        this.version = version;
    }

    /**
     * Registers a new online node.
     *
     * @param ownerId the identifier of the owning provider
     * @param capacity the total capacity of the node
     * @return the new, not yet persisted node
     */
    public static Node register(Long ownerId, ResourceVector capacity) {
        return register(ownerId, capacity, NodeStatus.ONLINE);
    }

    /**
     * Registers a new node with an explicit status.
     *
     * @param ownerId the identifier of the owning provider
     * @param capacity the total capacity of the node
     * @param status the initial status
     * @return the new, not yet persisted node
     */
    public static Node register(Long ownerId, ResourceVector capacity, NodeStatus status) {
        return new Node(null, ownerId, capacity, status, INITIAL_VERSION);
    }

    /**
     * Rebuilds a persisted node.
     *
     * @param id the persistent identifier, must be positive
     * @param ownerId the identifier of the owning provider
     * @param capacity the total capacity of the node
     * @param status the current status
     * @param version the optimistic-locking version
     * @return the reconstituted node
     * @throws DomainValidationException if the identifier is not positive or any value is invalid
     */
    public static Node reconstitute(Long id, Long ownerId, ResourceVector capacity, NodeStatus status, long version) {
        if (id == null || id <= 0) {
            throw new DomainValidationException("Node id must be positive");
        }
        return new Node(id, ownerId, capacity, status, version);
    }

    /**
     * Tells whether the given user owns this node.
     *
     * @param userId the user identifier to check
     * @return {@code true} if the user is the owner
     */
    public boolean isOwnedBy(Long userId) {
        return ownerId.equals(userId);
    }

    /**
     * Ensures that the given user owns this node.
     *
     * @param userId the user identifier to check
     * @throws DomainValidationException if the identifier is {@code null}
     * @throws UnauthorizedOperationException if the user is not the owner
     */
    public void requireOwnedBy(Long userId) {
        if (userId == null) {
            throw new DomainValidationException("User id must not be null");
        }
        if (!isOwnedBy(userId)) {
            throw new UnauthorizedOperationException("User " + userId + " does not own node " + id);
        }
    }

    /**
     * Tells whether the node is online.
     *
     * @return {@code true} if the status is {@link NodeStatus#ONLINE}
     */
    public boolean isOnline() {
        return status == NodeStatus.ONLINE;
    }

    /**
     * Computes the capacity that is still free.
     *
     * @param allocated the resources already allocated on this node
     * @return the capacity minus the allocated resources
     * @throws DomainValidationException if the allocation is {@code null}
     * @throws InsufficientCapacityException if the allocation exceeds the capacity
     */
    public ResourceVector availableCapacity(ResourceVector allocated) {
        if (allocated == null) {
            throw new DomainValidationException("Allocated resources must not be null");
        }
        if (!allocated.fitsWithin(capacity)) {
            throw new InsufficientCapacityException(
                    "Allocated resources " + allocated + " exceed node capacity " + capacity);
        }
        return capacity.subtract(allocated);
    }

    /**
     * Tells whether the requested resources still fit next to the current allocations.
     *
     * @param requested the resources to place
     * @param currentlyAllocated the resources already allocated on this node
     * @return {@code true} if the request fits into the remaining capacity
     * @throws DomainValidationException if either argument is {@code null}
     */
    public boolean canAccommodate(ResourceVector requested, ResourceVector currentlyAllocated) {
        if (requested == null) {
            throw new DomainValidationException("Requested resources must not be null");
        }
        if (currentlyAllocated == null) {
            throw new DomainValidationException("Allocated resources must not be null");
        }
        if (!currentlyAllocated.fitsWithin(capacity)) {
            return false;
        }
        return requested.fitsWithin(capacity.subtract(currentlyAllocated));
    }

    /**
     * Replaces the node capacity.
     *
     * @param newCapacity the new total capacity
     * @param currentlyAllocated the resources already allocated on this node
     * @throws DomainValidationException if either argument is {@code null}
     * @throws InsufficientCapacityException if the new capacity cannot hold the current allocations
     */
    public void updateCapacity(ResourceVector newCapacity, ResourceVector currentlyAllocated) {
        if (newCapacity == null) {
            throw new DomainValidationException("New capacity must not be null");
        }
        if (currentlyAllocated == null) {
            throw new DomainValidationException("Allocated resources must not be null");
        }
        if (!currentlyAllocated.fitsWithin(newCapacity)) {
            throw new InsufficientCapacityException(
                    "New capacity " + newCapacity + " cannot hold allocated resources " + currentlyAllocated);
        }
        capacity = newCapacity;
    }

    /**
     * Changes the availability status.
     *
     * @param newStatus the new status
     * @throws DomainValidationException if the status is {@code null}
     */
    public void changeStatus(NodeStatus newStatus) {
        if (newStatus == null) {
            throw new DomainValidationException("Node status must not be null");
        }
        status = newStatus;
    }

    /**
     * Returns the persistent identifier.
     *
     * @return the identifier, or {@code null} if the node is not persisted yet
     */
    public Long id() {
        return id;
    }

    /**
     * Returns the owner identifier.
     *
     * @return the identifier of the owning provider
     */
    public Long ownerId() {
        return ownerId;
    }

    /**
     * Returns the total capacity.
     *
     * @return the capacity
     */
    public ResourceVector capacity() {
        return capacity;
    }

    /**
     * Returns the availability status.
     *
     * @return the status
     */
    public NodeStatus status() {
        return status;
    }

    /**
     * Returns the optimistic-locking version.
     *
     * @return the version
     */
    public long version() {
        return version;
    }

    @Override
    public String toString() {
        return "Node[id=" + id + ", ownerId=" + ownerId + ", capacity=" + capacity + ", status=" + status
                + ", version=" + version + "]";
    }
}

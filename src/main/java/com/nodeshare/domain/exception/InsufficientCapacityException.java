package com.nodeshare.domain.exception;

/**
 * Signals that a node does not have enough free capacity for the requested allocation.
 */
public final class InsufficientCapacityException extends DomainConflictException {

    /**
     * Creates an insufficient-capacity exception.
     *
     * @param message human-readable description of the capacity shortfall
     */
    public InsufficientCapacityException(String message) {
        super(message);
    }
}

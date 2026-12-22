package com.nodeshare.domain.exception;

/**
 * Signals that a rental cannot perform the requested transition from its current state.
 */
public final class InvalidRentalStateException extends DomainConflictException {

    /**
     * Creates an invalid-rental-state exception.
     *
     * @param message human-readable description of the illegal transition
     */
    public InvalidRentalStateException(String message) {
        super(message);
    }
}

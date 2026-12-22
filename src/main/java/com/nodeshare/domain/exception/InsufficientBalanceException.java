package com.nodeshare.domain.exception;

/**
 * Signals that a user's virtual balance is too low to cover a charge.
 */
public final class InsufficientBalanceException extends DomainConflictException {

    /**
     * Creates an insufficient-balance exception.
     *
     * @param message human-readable description of the balance shortfall
     */
    public InsufficientBalanceException(String message) {
        super(message);
    }
}

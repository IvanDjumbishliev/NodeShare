package com.nodeshare.domain.exception;

/**
 * Base type for domain failures caused by a conflict between a requested operation and the current state of the
 * domain (duplicates, exhausted capacity, insufficient funds or illegal state transitions).
 */
public abstract class DomainConflictException extends DomainException {

    /**
     * Creates a conflict exception with a descriptive message.
     *
     * @param message human-readable description of the conflict
     */
    protected DomainConflictException(String message) {
        super(message);
    }

    /**
     * Creates a conflict exception with a descriptive message and an underlying cause.
     *
     * @param message human-readable description of the conflict
     * @param cause the underlying cause of the conflict
     */
    protected DomainConflictException(String message, Throwable cause) {
        super(message, cause);
    }
}

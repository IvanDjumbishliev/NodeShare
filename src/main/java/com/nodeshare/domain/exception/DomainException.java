package com.nodeshare.domain.exception;

/**
 * Root of the NodeShare domain exception hierarchy.
 *
 * <p>All business-rule violations raised by the pure domain layer extend this type, which allows the outer layers to
 * translate them into transport-specific errors without the domain knowing anything about those layers.
 */
public abstract class DomainException extends RuntimeException {

    /**
     * Creates a domain exception with a descriptive message.
     *
     * @param message human-readable description of the violated rule
     */
    protected DomainException(String message) {
        super(message);
    }

    /**
     * Creates a domain exception with a descriptive message and an underlying cause.
     *
     * @param message human-readable description of the violated rule
     * @param cause the underlying cause of the violation
     */
    protected DomainException(String message, Throwable cause) {
        super(message, cause);
    }
}

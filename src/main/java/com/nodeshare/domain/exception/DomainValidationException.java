package com.nodeshare.domain.exception;

/**
 * Signals that a value or argument supplied to the domain violates a validation rule.
 */
public final class DomainValidationException extends DomainException {

    /**
     * Creates a validation exception with a descriptive message.
     *
     * @param message human-readable description of the validation failure
     */
    public DomainValidationException(String message) {
        super(message);
    }

    /**
     * Creates a validation exception with a descriptive message and an underlying cause.
     *
     * @param message human-readable description of the validation failure
     * @param cause the underlying cause of the validation failure
     */
    public DomainValidationException(String message, Throwable cause) {
        super(message, cause);
    }
}

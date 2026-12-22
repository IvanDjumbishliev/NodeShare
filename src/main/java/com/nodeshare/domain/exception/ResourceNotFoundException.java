package com.nodeshare.domain.exception;

/**
 * Signals that a requested domain resource does not exist.
 */
public final class ResourceNotFoundException extends DomainException {

    /**
     * Creates a resource-not-found exception.
     *
     * @param message human-readable description of the missing resource
     */
    public ResourceNotFoundException(String message) {
        super(message);
    }
}

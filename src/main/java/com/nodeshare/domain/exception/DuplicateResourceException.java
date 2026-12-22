package com.nodeshare.domain.exception;

/**
 * Signals an attempt to create a resource that already exists, such as registering an e-mail twice.
 */
public final class DuplicateResourceException extends DomainConflictException {

    /**
     * Creates a duplicate-resource exception.
     *
     * @param message human-readable description of the duplicated resource
     */
    public DuplicateResourceException(String message) {
        super(message);
    }
}

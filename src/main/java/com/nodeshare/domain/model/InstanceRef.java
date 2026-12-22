package com.nodeshare.domain.model;

import com.nodeshare.domain.exception.DomainValidationException;

/**
 * Opaque reference to the runtime instance (container, VM or volume) backing a rental.
 *
 * @param value trimmed, non-blank identifier of at most {@value #MAX_LENGTH} characters
 */
public record InstanceRef(String value) {

    /** Maximum number of characters allowed in an instance reference. */
    public static final int MAX_LENGTH = 255;

    /**
     * Creates an instance reference, trimming surrounding whitespace.
     *
     * @throws DomainValidationException if the value is {@code null}, blank or longer than {@link #MAX_LENGTH}
     */
    public InstanceRef {
        if (value == null) {
            throw new DomainValidationException("Instance reference must not be null");
        }
        value = value.trim();
        if (value.isEmpty()) {
            throw new DomainValidationException("Instance reference must not be blank");
        }
        if (value.length() > MAX_LENGTH) {
            throw new DomainValidationException("Instance reference must not exceed " + MAX_LENGTH + " characters");
        }
    }
}

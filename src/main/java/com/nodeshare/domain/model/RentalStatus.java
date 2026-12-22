package com.nodeshare.domain.model;

/**
 * Lifecycle state of a rental.
 */
public enum RentalStatus {

    /** The rental is running and holds node resources. */
    ACTIVE,

    /** The customer ended the rental before its expiry time. */
    TERMINATED,

    /** The rental reached its expiry time and was released. */
    EXPIRED
}

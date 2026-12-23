package com.nodeshare.domain.exception;

/** Signals that a resource changed or was removed before an update could be saved. */
public final class StaleResourceException extends DomainConflictException {

    public StaleResourceException(String message, Throwable cause) {
        super(message, cause);
    }
}

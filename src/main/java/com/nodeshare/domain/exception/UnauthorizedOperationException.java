package com.nodeshare.domain.exception;

/**
 * Signals that an actor attempted an operation on a resource it does not own or lacks the capability to perform.
 */
public final class UnauthorizedOperationException extends DomainException {

    /**
     * Creates an unauthorized-operation exception.
     *
     * @param message human-readable description of the denied operation
     */
    public UnauthorizedOperationException(String message) {
        super(message);
    }
}

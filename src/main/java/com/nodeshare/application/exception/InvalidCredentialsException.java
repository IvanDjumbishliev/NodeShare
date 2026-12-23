package com.nodeshare.application.exception;

/**
 * Signals that authentication failed due to missing, unknown, or mismatched credentials.
 */
public final class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException(String message) {
        super(message);
    }
}

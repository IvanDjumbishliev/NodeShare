package com.nodeshare.presentation.dto;

import java.time.Instant;
import java.util.Map;

/**
 * Predictable, sanitized API error response body.
 */
public record ApiErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path,
        Map<String, String> fieldErrors) {

    public ApiErrorResponse {
        fieldErrors = fieldErrors == null ? Map.of() : Map.copyOf(fieldErrors);
    }
}

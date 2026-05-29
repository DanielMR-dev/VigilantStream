package com.vigilantstream.infrastructure.adapters.in.rest;

import java.time.ZonedDateTime;
import java.util.Objects;

/**
 * Standardized error response for the REST API.
 * Lives in the infrastructure layer, NOT in the domain.
 */
public record ErrorResponse(
        ZonedDateTime timestamp,
        int status,
        String error,
        String message,
        String path
) {
    public ErrorResponse {
        Objects.requireNonNull(timestamp, "timestamp cannot be null");
        Objects.requireNonNull(error, "error cannot be null");
        Objects.requireNonNull(message, "message cannot be null");
        Objects.requireNonNull(path, "path cannot be null");
        if (status < 100 || status >= 600) {
            throw new IllegalArgumentException("HTTP status must be a valid code (100-599)");
        }
    }

    /**
     * Factory method that auto-populates the timestamp with {@link ZonedDateTime#now()}.
     */
    public static ErrorResponse of(int status, String error, String message, String path) {
        return new ErrorResponse(ZonedDateTime.now(), status, error, message, path);
    }
}

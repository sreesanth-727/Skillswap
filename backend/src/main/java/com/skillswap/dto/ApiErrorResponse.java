package com.skillswap.dto;

import java.time.Instant;
import java.util.Map;

/**
 * Standard JSON error payload returned by exception handlers and security entry points.
 */
public record ApiErrorResponse(
    Instant timestamp,
    int status,
    String error,
    String message,
    String path,
    Map<String, String> validationErrors
) {
    public static ApiErrorResponse of(int status, String error, String message, String path) {
        return new ApiErrorResponse(Instant.now(), status, error, message, path, null);
    }

    public static ApiErrorResponse validation(String message, String path, Map<String, String> validationErrors) {
        return new ApiErrorResponse(Instant.now(), 400, "Bad Request", message, path, validationErrors);
    }
}

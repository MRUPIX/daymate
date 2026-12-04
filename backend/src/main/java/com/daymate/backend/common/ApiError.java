package com.daymate.backend.common;

import java.time.Instant;
import java.util.Map;

/**
 * Standard JSON error payload returned by API exception handlers.
 */
public record ApiError(
        String code,
        String message,
        Map<String, String> fieldErrors,
        Instant timestamp) {

    public static ApiError of(String code, String message) {
        return new ApiError(code, message, Map.of(), Instant.now());
    }

    public static ApiError validation(String message, Map<String, String> fieldErrors) {
        return new ApiError("validation_failed", message, fieldErrors, Instant.now());
    }
}

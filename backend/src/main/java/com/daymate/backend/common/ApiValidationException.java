package com.daymate.backend.common;

import java.util.Map;

/**
 * Base exception for domain-level field validation errors.
 */
public abstract class ApiValidationException extends RuntimeException {

    private final Map<String, String> fieldErrors;

    protected ApiValidationException(String field, String message) {
        super("Request validation failed.");
        this.fieldErrors = Map.of(field, message);
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}

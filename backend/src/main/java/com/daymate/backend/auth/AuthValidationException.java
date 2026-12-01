package com.daymate.backend.auth;

import java.util.Map;

public class AuthValidationException extends RuntimeException {

    private final Map<String, String> fieldErrors;

    public AuthValidationException(String field, String message) {
        super("Request validation failed.");
        this.fieldErrors = Map.of(field, message);
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}

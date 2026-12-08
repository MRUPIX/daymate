package com.daymate.backend.auth;

public enum UserRole {
    USER,
    ADMIN;

    public static UserRole fromValue(String rawValue) {
        if (rawValue == null) {
            throw new IllegalArgumentException("Role is required.");
        }
        return UserRole.valueOf(rawValue.trim().toUpperCase());
    }
}

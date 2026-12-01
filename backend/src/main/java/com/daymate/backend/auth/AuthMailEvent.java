package com.daymate.backend.auth;

record AuthMailEvent(
        Type type,
        String email,
        String fullName,
        String token) {

    enum Type {
        EMAIL_VERIFICATION,
        PASSWORD_RESET,
        PASSWORD_CHANGED
    }
}

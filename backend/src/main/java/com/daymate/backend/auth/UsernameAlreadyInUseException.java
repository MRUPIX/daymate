package com.daymate.backend.auth;

public class UsernameAlreadyInUseException extends RuntimeException {

    public UsernameAlreadyInUseException() {
        super("An account with this username already exists.");
    }
}

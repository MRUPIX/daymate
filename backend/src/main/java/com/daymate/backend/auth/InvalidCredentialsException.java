package com.daymate.backend.auth;

public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("The username, email, or password is incorrect.");
    }
}

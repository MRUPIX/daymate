package com.daymate.backend.auth;

public class InvalidAuthTokenException extends RuntimeException {

    public InvalidAuthTokenException() {
        super("The authentication token is invalid or has expired.");
    }
}

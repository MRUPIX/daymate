package com.daymate.backend.common;

public class UnauthorizedException extends RuntimeException {

    public UnauthorizedException() {
        super("Authentication is required.");
    }
}

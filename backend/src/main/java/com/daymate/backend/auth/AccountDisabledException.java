package com.daymate.backend.auth;

public class AccountDisabledException extends RuntimeException {

    public AccountDisabledException() {
        super("This account has been disabled.");
    }
}

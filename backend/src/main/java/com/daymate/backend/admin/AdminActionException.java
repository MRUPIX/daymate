package com.daymate.backend.admin;

public class AdminActionException extends RuntimeException {

    private final String code;

    public AdminActionException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}

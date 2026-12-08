package com.daymate.backend.admin;

public class AdminNotFoundException extends RuntimeException {

    private final String code;

    public AdminNotFoundException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}

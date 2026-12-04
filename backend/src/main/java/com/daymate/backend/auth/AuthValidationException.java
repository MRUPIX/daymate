package com.daymate.backend.auth;

import com.daymate.backend.common.ApiValidationException;

public class AuthValidationException extends ApiValidationException {

    public AuthValidationException(String field, String message) {
        super(field, message);
    }
}

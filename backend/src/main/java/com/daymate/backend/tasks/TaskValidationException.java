package com.daymate.backend.tasks;

import com.daymate.backend.common.ApiValidationException;

public class TaskValidationException extends ApiValidationException {

    public TaskValidationException(String field, String message) {
        super(field, message);
    }
}

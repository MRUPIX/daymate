package com.daymate.backend.tasks;

import java.time.Instant;
import java.util.Map;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(basePackageClasses = TaskExceptionHandler.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TaskExceptionHandler {

    @ExceptionHandler(TaskValidationException.class)
    ResponseEntity<TaskApiError> taskValidationFailed(TaskValidationException exception) {
        return ResponseEntity.badRequest().body(new TaskApiError(
                "validation_failed",
                exception.getMessage(),
                exception.getFieldErrors(),
                Instant.now()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<TaskApiError> malformedTaskRequest(HttpMessageNotReadableException exception) {
        Throwable cursor = exception.getCause();
        while (cursor != null) {
            if (cursor instanceof TaskValidationException validationException) {
                return taskValidationFailed(validationException);
            }
            cursor = cursor.getCause();
        }
        return ResponseEntity.badRequest().body(new TaskApiError(
                "malformed_request",
                "The request body is missing or malformed.",
                Map.of(),
                Instant.now()));
    }

    @ExceptionHandler(TaskNotFoundException.class)
    ResponseEntity<TaskApiError> taskNotFound(TaskNotFoundException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(new TaskApiError(
                "task_not_found",
                exception.getMessage(),
                Map.of(),
                Instant.now()));
    }

    record TaskApiError(
            String code,
            String message,
            Map<String, String> fieldErrors,
            Instant timestamp) {
    }
}

package com.daymate.backend.common;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Cross-module handler for bean validation, malformed JSON, and authentication subject errors.
 */
@RestControllerAdvice
@Order(Ordered.LOWEST_PRECEDENCE)
public class GlobalExceptionHandler {

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> validationFailed(MethodArgumentNotValidException exception) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors().forEach(error ->
                fieldErrors.putIfAbsent(error.getField(), error.getDefaultMessage()));
        return ResponseEntity.badRequest().body(
                ApiError.validation("Request validation failed.", fieldErrors));
    }

    @ExceptionHandler(ApiValidationException.class)
    ResponseEntity<ApiError> domainValidationFailed(ApiValidationException exception) {
        return ResponseEntity.badRequest().body(
                ApiError.validation(exception.getMessage(), exception.getFieldErrors()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<ApiError> malformedRequest(HttpMessageNotReadableException exception) {
        Throwable cursor = exception.getCause();
        while (cursor != null) {
            if (cursor instanceof ApiValidationException validationException) {
                return domainValidationFailed(validationException);
            }
            cursor = cursor.getCause();
        }
        return ResponseEntity.badRequest().body(
                ApiError.of("malformed_request", "The request body is missing or malformed."));
    }

    @ExceptionHandler(UnauthorizedException.class)
    ResponseEntity<ApiError> unauthorized(UnauthorizedException exception) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(ApiError.of("unauthorized", exception.getMessage()));
    }
}

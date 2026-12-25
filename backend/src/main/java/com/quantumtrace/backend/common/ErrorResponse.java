package com.quantumtrace.backend.common;

import java.time.Instant;
import java.util.Map;

// Standard wrapper for error responses returned by GlobalExceptionHandler.
public record ErrorResponse(
        boolean success,
        int status,
        String error,
        String message,
        String path,
        Map<String, String> fieldErrors,
        Instant timestamp
) {
    public static ErrorResponse of(int status, String error, String message, String path) {
        return new ErrorResponse(false, status, error, message, path, Map.of(), Instant.now());
    }

    public static ErrorResponse validation(int status, String message, String path, Map<String, String> fieldErrors) {
        return new ErrorResponse(false, status, "VALIDATION_ERROR", message, path, fieldErrors, Instant.now());
    }
}


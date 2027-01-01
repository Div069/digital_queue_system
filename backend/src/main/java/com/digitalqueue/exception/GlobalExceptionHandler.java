package com.digitalqueue.exception;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    ResponseEntity<Map<String, Object>> handleApi(ApiException ex) {
        if (ex.getStatus().is5xxServerError()) {
            log.error("API error {}: {}", ex.getCode(), ex.getMessage());
        } else {
            log.debug("API client error {}: {}", ex.getCode(), ex.getMessage());
        }
        return ResponseEntity.status(ex.getStatus()).body(Map.of(
                "error", ex.getCode(),
                "message", ex.getMessage()));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<Map<String, Object>> handleIntegrity(DataIntegrityViolationException ex) {
        log.warn("Enroll integrity conflict: {}", ex.getMostSpecificCause().getMessage());
        String raw = ex.getMostSpecificCause().getMessage();
        String message = raw != null && raw.contains("phone")
                ? "Phone already has an active token"
                : "Could not enroll; try again or use a different phone";
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("error", "ENROLL_CONFLICT", "message", message));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException ex) {
        String message = ex.getBindingResult().getFieldErrors().stream()
                .findFirst()
                .map(f -> f.getField() + ": " + f.getDefaultMessage())
                .orElse("validation failed");
        log.debug("Validation failed: {}", message);
        return ResponseEntity.badRequest().body(Map.of("error", "VALIDATION", "message", message));
    }

    @ExceptionHandler({DataAccessException.class, RedisConnectionFailureException.class})
    ResponseEntity<Map<String, Object>> handleDatastore(RuntimeException ex) {
        log.error("Datastore unavailable or query failed", ex);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of(
                        "error",
                        "SERVICE_UNAVAILABLE",
                        "message",
                        "Queue is temporarily unavailable. Please try again in a moment."));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Map<String, Object>> handleUnexpected(Exception ex) {
        log.error("Unhandled server error", ex);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of(
                        "error",
                        "INTERNAL_ERROR",
                        "message",
                        "Something went wrong. Please try again."));
    }
}
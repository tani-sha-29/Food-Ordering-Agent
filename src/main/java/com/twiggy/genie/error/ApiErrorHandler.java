package com.twiggy.genie.error;

import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice
public class ApiErrorHandler {
    public record Body(String error, String message, Map<String, Object> details) {}

    @ExceptionHandler(ApiException.class)
    ResponseEntity<Body> api(ApiException e) {
        return ResponseEntity.status(e.status).body(new Body(e.code, e.getMessage(), e.details));
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    ResponseEntity<Body> invalid(Exception e) {
        return ResponseEntity.badRequest().body(new Body("invalid_request", "Request body is invalid", Map.of()));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<Body> conflict(Exception e) {
        return ResponseEntity.status(409).body(new Body("conflict", "Conflicting data", Map.of()));
    }
}

package com.gia.poccontratos.exception;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;
import java.util.stream.Collectors;

/**
 * Manejador global de excepciones para la API REST.
 * Convierte excepciones de negocio en respuestas HTTP con cuerpo JSON claro.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** 404 — plantilla no encontrada */
    @ExceptionHandler(TemplateNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleNotFound(
            TemplateNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(Map.of("error", ex.getMessage()));
    }

    /** 400 — variables requeridas faltantes o datos inválidos */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleBadRequest(
            IllegalArgumentException ex) {
        return ResponseEntity.badRequest()
                .body(Map.of("error", ex.getMessage()));
    }

    /** 400 — validaciones de @Valid fallidas */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidation(
            MethodArgumentNotValidException ex) {
        String errors = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> e.getField() + ": " + e.getDefaultMessage())
                .collect(Collectors.joining(", "));
        return ResponseEntity.badRequest()
                .body(Map.of("error", errors));
    }

    /** 500 — error interno (Jasper, BD, etc.) */
    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<Map<String, String>> handleInternal(
            RuntimeException ex) {
        return ResponseEntity.internalServerError()
                .body(Map.of("error", "Error interno al procesar la solicitud"));
    }
}
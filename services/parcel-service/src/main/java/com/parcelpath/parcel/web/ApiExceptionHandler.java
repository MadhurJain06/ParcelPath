package com.parcelpath.parcel.web;

import com.parcelpath.parcel.dto.ApiError;
import com.parcelpath.parcel.exception.IdempotencyConflictException;
import com.parcelpath.parcel.exception.InvalidParcelStateException;
import com.parcelpath.parcel.exception.InvalidRequestException;
import com.parcelpath.parcel.exception.ParcelNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.MissingRequestHeaderException;

@RestControllerAdvice
public class ApiExceptionHandler {

    private final ErrorResponseWriter writer;

    public ApiExceptionHandler(ErrorResponseWriter writer) {
        this.writer = writer;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ApiError> invalidBody(MethodArgumentNotValidException exception) {
        String fields = exception.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getField).distinct().sorted()
                .reduce((left, right) -> left + ", " + right).orElse("request");
        return response(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Invalid fields: " + fields + ".");
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            MissingRequestHeaderException.class,
            IllegalArgumentException.class, InvalidRequestException.class})
    ResponseEntity<ApiError> invalidRequest(Exception exception) {
        return response(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "Request is malformed or invalid.");
    }

    @ExceptionHandler(ParcelNotFoundException.class)
    ResponseEntity<ApiError> notFound(ParcelNotFoundException exception) {
        return response(HttpStatus.NOT_FOUND, "PARCEL_NOT_FOUND", exception.getMessage());
    }

    @ExceptionHandler({InvalidParcelStateException.class, IdempotencyConflictException.class,
            OptimisticLockingFailureException.class, DataIntegrityViolationException.class})
    ResponseEntity<ApiError> conflict(Exception exception) {
        String message = exception instanceof IdempotencyConflictException
                ? exception.getMessage() : "Parcel state conflicts with this request.";
        return response(HttpStatus.CONFLICT, "CONFLICT", message);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> unexpected(Exception exception) {
        return response(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "The request could not be completed.");
    }

    private ResponseEntity<ApiError> response(HttpStatus status, String code, String message) {
        return ResponseEntity.status(status).body(writer.body(status.value(), code, message));
    }
}

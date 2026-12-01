package com.parcelpath.parcel.web;

import com.parcelpath.parcel.dto.ApiError;
import com.parcelpath.parcel.exception.IdempotencyConflictException;
import com.parcelpath.parcel.exception.InvalidParcelStateException;
import com.parcelpath.parcel.exception.InvalidRequestException;
import com.parcelpath.parcel.exception.ParcelNotFoundException;
import com.parcelpath.parcel.exception.PickupVerificationException;
import com.parcelpath.parcel.exception.PickupServiceUnavailableException;
import com.parcelpath.parcel.exception.PickupCooldownException;
import com.parcelpath.parcel.exception.PickupAttemptsLockedException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

    private static final Logger LOGGER = LoggerFactory.getLogger(ApiExceptionHandler.class);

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

    @ExceptionHandler(PickupVerificationException.class)
    ResponseEntity<ApiError> invalidOtp(PickupVerificationException exception) {
        return response(HttpStatus.UNPROCESSABLE_ENTITY, exception.getResultCode(), exception.getMessage());
    }

    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    ResponseEntity<ApiError> forbidden(org.springframework.security.access.AccessDeniedException exception) {
        return response(HttpStatus.FORBIDDEN, "FORBIDDEN", "Access is not permitted.");
    }

    @ExceptionHandler(PickupServiceUnavailableException.class)
    ResponseEntity<ApiError> pickupUnavailable(PickupServiceUnavailableException exception) {
        return response(HttpStatus.SERVICE_UNAVAILABLE, "PICKUP_UNAVAILABLE", exception.getMessage());
    }

    @ExceptionHandler(PickupCooldownException.class)
    ResponseEntity<ApiError> pickupCooldown(PickupCooldownException exception) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).header("Retry-After", "30")
                .body(writer.body(429, "OTP_COOLDOWN", exception.getMessage()));
    }

    @ExceptionHandler(PickupAttemptsLockedException.class)
    ResponseEntity<ApiError> pickupAttemptsLocked(PickupAttemptsLockedException exception) {
        return response(HttpStatus.TOO_MANY_REQUESTS, "OTP_LOCKED", exception.getMessage());
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ApiError> unexpected(Exception exception, HttpServletRequest request) {
        ApiError error = writer.body(HttpStatus.INTERNAL_SERVER_ERROR.value(), "INTERNAL_ERROR",
                "The request could not be completed.");
        LOGGER.error("Unhandled request method={} path={} traceId={}",
                request.getMethod(), request.getRequestURI(), error.traceId(), exception);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(error);
    }

    private ResponseEntity<ApiError> response(HttpStatus status, String code, String message) {
        return ResponseEntity.status(status).body(writer.body(status.value(), code, message));
    }
}

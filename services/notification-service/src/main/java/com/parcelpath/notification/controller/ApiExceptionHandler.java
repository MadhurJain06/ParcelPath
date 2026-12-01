package com.parcelpath.notification.controller;

import com.parcelpath.notification.service.NotificationNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.*;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.slf4j.MDC;
import java.time.Instant;
import java.util.UUID;

@RestControllerAdvice
public class ApiExceptionHandler {
    public record ErrorResponse(Instant timestamp,int status,String code,String message,String traceId){}
    @ExceptionHandler(NotificationNotFoundException.class) ResponseEntity<ErrorResponse> notFound(HttpServletRequest r){return error(r,404,"NOTIFICATION_NOT_FOUND","Notification was not found.");}
    @ExceptionHandler({MethodArgumentNotValidException.class,HandlerMethodValidationException.class,IllegalArgumentException.class,
            HttpMessageNotReadableException.class,MethodArgumentTypeMismatchException.class,MissingServletRequestParameterException.class})
    ResponseEntity<ErrorResponse> invalid(HttpServletRequest r){return error(r,400,"INVALID_REQUEST","Request is invalid.");}
    @ExceptionHandler(MissingRequestHeaderException.class)
    ResponseEntity<ErrorResponse> missingHeader(HttpServletRequest r,MissingRequestHeaderException e){
        boolean serviceToken=e.getHeaderName().equals("X-ParcelPath-Service-Token");
        return error(r,serviceToken?401:400,serviceToken?"UNAUTHORIZED":"INVALID_REQUEST",serviceToken?"Internal service authentication is required.":"Request is invalid.");
    }
    @ExceptionHandler(ResponseStatusException.class) ResponseEntity<ErrorResponse> status(ResponseStatusException e,HttpServletRequest r){return error(r,e.getStatusCode().value(),e.getStatusCode().value()==401?"UNAUTHORIZED":"REQUEST_REJECTED","Request could not be authorized.");}
    @ExceptionHandler(Exception.class) ResponseEntity<ErrorResponse> unexpected(HttpServletRequest r){return error(r,500,"INTERNAL_ERROR","An unexpected error occurred.");}
    private ResponseEntity<ErrorResponse> error(HttpServletRequest r,int status,String code,String message){String trace=MDC.get("traceId");if(trace==null||trace.isBlank())trace=UUID.randomUUID().toString();return ResponseEntity.status(status).body(new ErrorResponse(Instant.now(),status,code,message,trace));}
}

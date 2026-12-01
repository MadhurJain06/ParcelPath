package com.parcelpath.pickup.web;
import com.parcelpath.pickup.exception.PickupException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import java.util.Map;
@RestControllerAdvice
public class PickupExceptionHandler {
    @ExceptionHandler(PickupException.class)
    ResponseEntity<Map<String,String>> pickup(PickupException e){var response=ResponseEntity.status(e.getStatus());if(e.getStatus().value()==429)response.header("Retry-After","30");return response.body(Map.of("code",e.getCode(),"message",e.getMessage()));}
}

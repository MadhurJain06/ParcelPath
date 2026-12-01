package com.parcelpath.notification.controller;

import com.parcelpath.notification.dto.ParcelReadyEvent;
import com.parcelpath.notification.service.NotificationService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@RestController @RequestMapping("/internal/v1/events")
public class InternalEventController {
    private final NotificationService service; private final byte[] expected;
    public InternalEventController(NotificationService service,@Value("${parcelpath.internal.service-token}") String token){
        if(token.length()<32)throw new IllegalStateException("PARCELPATH_INTERNAL_SERVICE_TOKEN must contain at least 32 characters");
        this.service=service; this.expected=token.getBytes(StandardCharsets.UTF_8);
    }
    @PostMapping("/parcel-ready") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void receive(@RequestHeader(value="X-ParcelPath-Service-Token",required=false) String token,@Valid @RequestBody ParcelReadyEvent event){
        if(token==null||!MessageDigest.isEqual(expected,token.getBytes(StandardCharsets.UTF_8)))throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        service.accept(event);
    }
}

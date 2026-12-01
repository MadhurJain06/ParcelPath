package com.parcelpath.notification.controller;

import com.parcelpath.notification.dto.*;
import com.parcelpath.notification.service.NotificationService;
import com.parcelpath.notification.service.NotificationNotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import java.util.UUID;

@RestController @Validated @RequestMapping("/api/v1/notifications")
public class NotificationController {
    private final NotificationService service;
    public NotificationController(NotificationService service){this.service=service;}
    @GetMapping public PageResponse<NotificationResponse> list(JwtAuthenticationToken auth,@RequestParam(defaultValue="0") @Min(0) int page,@RequestParam(defaultValue="20") @Min(1) @Max(100) int size){return service.list(UUID.fromString(auth.getToken().getSubject()),page,size,false);}
    @GetMapping("/unread") public PageResponse<NotificationResponse> unread(JwtAuthenticationToken auth,@RequestParam(defaultValue="0") @Min(0) int page,@RequestParam(defaultValue="20") @Min(1) @Max(100) int size){return service.list(UUID.fromString(auth.getToken().getSubject()),page,size,true);}
    @PatchMapping("/{notificationId}/read") public NotificationResponse markRead(JwtAuthenticationToken auth,@PathVariable UUID notificationId){return service.markRead(notificationId,UUID.fromString(auth.getToken().getSubject()));}
}

package com.parcelpath.pickup.controller;

import com.parcelpath.pickup.dto.*;
import com.parcelpath.pickup.service.PickupService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.security.MessageDigest;

@RestController
@RequestMapping("/internal/v1/otp")
public class InternalPickupController {
    private final PickupService pickupService; private final byte[] serviceToken;
    public InternalPickupController(PickupService pickupService,@Value("${parcelpath.internal.service-token}") String serviceToken){this.pickupService=pickupService;this.serviceToken=serviceToken.getBytes(java.nio.charset.StandardCharsets.UTF_8);if(serviceToken.length()<32)throw new IllegalStateException("PARCELPATH_INTERNAL_SERVICE_TOKEN must contain at least 32 characters");}
    @PostMapping("/issue")
    public IssueOtpResponse issue(@RequestHeader("X-ParcelPath-Service-Token") String token,
                                  @RequestHeader("Idempotency-Key") String key,@Valid @RequestBody IssueOtpRequest request){authorize(token);return pickupService.issue(request,key);}
    @PostMapping("/verify")
    public VerifyOtpResponse verify(@RequestHeader("X-ParcelPath-Service-Token") String token,@Valid @RequestBody VerifyOtpRequest request){authorize(token);return pickupService.verify(request);}
    private void authorize(String token){if(!MessageDigest.isEqual(serviceToken,token.getBytes(java.nio.charset.StandardCharsets.UTF_8)))throw new org.springframework.web.server.ResponseStatusException(HttpStatus.UNAUTHORIZED);}
}

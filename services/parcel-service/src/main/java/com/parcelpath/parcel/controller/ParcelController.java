package com.parcelpath.parcel.controller;

import com.parcelpath.parcel.dto.HistoryResponse;
import com.parcelpath.parcel.dto.MarkReadyRequest;
import com.parcelpath.parcel.dto.PageResponse;
import com.parcelpath.parcel.dto.ParcelDetailsResponse;
import com.parcelpath.parcel.dto.ParcelListItem;
import com.parcelpath.parcel.dto.ParcelRegistrationRequest;
import com.parcelpath.parcel.dto.ParcelResponse;
import com.parcelpath.parcel.dto.ReadyResponse;
import com.parcelpath.parcel.dto.PickupOtpResponse;
import com.parcelpath.parcel.dto.PickupVerificationRequest;
import com.parcelpath.parcel.dto.PickupVerificationResponse;
import com.parcelpath.parcel.entity.ParcelStatus;
import com.parcelpath.parcel.security.AuthenticatedActor;
import com.parcelpath.parcel.service.ParcelService;
import com.parcelpath.parcel.service.RequestIdempotencyService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/parcels")
@Validated
public class ParcelController {

    private final ParcelService parcelService;

    public ParcelController(ParcelService parcelService) {
        this.parcelService = parcelService;
    }

    @PostMapping
    public ResponseEntity<ParcelResponse> register(@Valid @RequestBody ParcelRegistrationRequest request,
                                                    @RequestHeader("Idempotency-Key") String idempotencyKey,
                                                    JwtAuthenticationToken authentication) {
        RequestIdempotencyService.StoredResponse<ParcelResponse> result =
                parcelService.register(request, idempotencyKey, AuthenticatedActor.from(authentication));
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest()
                        .path("/{parcelId}").buildAndExpand(result.body().id()).toUri())
                .body(result.body());
    }

    @GetMapping("/{parcelId}")
    public ParcelDetailsResponse get(@PathVariable UUID parcelId, JwtAuthenticationToken authentication) {
        return parcelService.get(parcelId, AuthenticatedActor.from(authentication));
    }

    @GetMapping("/my")
    public PageResponse<ParcelListItem> my(@RequestParam(defaultValue = "0") int page,
                                           @RequestParam(defaultValue = "20") int size,
                                           JwtAuthenticationToken authentication) {
        return parcelService.myParcels(AuthenticatedActor.from(authentication), page, size);
    }

    @GetMapping
    public PageResponse<ParcelListItem> list(@RequestParam(required = false) UUID studentId,
                                             @RequestParam(required = false) ParcelStatus status,
                                             @RequestParam(required = false) String trackingCode,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "20") int size,
                                             JwtAuthenticationToken authentication) {
        return parcelService.list(AuthenticatedActor.from(authentication), studentId, status,
                trackingCode, page, size);
    }

    @GetMapping("/{parcelId}/history")
    public PageResponse<HistoryResponse> history(@PathVariable UUID parcelId,
                                                 @RequestParam(defaultValue = "0") int page,
                                                 @RequestParam(defaultValue = "20") int size,
                                                 JwtAuthenticationToken authentication) {
        return parcelService.history(parcelId, AuthenticatedActor.from(authentication), page, size);
    }

    @PatchMapping("/{parcelId}/ready")
    public ResponseEntity<ReadyResponse> markReady(@PathVariable UUID parcelId,
                                                   @RequestBody(required = false) @Valid MarkReadyRequest request,
                                                   @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
                                                   JwtAuthenticationToken authentication) {
        RequestIdempotencyService.StoredResponse<ReadyResponse> result = parcelService.markReady(
                parcelId, request, idempotencyKey, AuthenticatedActor.from(authentication));
        return ResponseEntity.status(result.status()).body(result.body());
    }

    @PostMapping("/{parcelId}/pickup-otp")
    public ResponseEntity<PickupOtpResponse> requestPickupOtp(@PathVariable UUID parcelId,
            @RequestHeader("Idempotency-Key") String idempotencyKey, JwtAuthenticationToken authentication) {
        return ResponseEntity.status(201).body(parcelService.requestPickupOtp(parcelId,idempotencyKey,AuthenticatedActor.from(authentication)));
    }

    @PostMapping("/{parcelId}/pickup-verifications")
    public PickupVerificationResponse verifyPickup(@PathVariable UUID parcelId,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody PickupVerificationRequest request, JwtAuthenticationToken authentication) {
        return parcelService.verifyPickup(parcelId,request,idempotencyKey,AuthenticatedActor.from(authentication));
    }
}

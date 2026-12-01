package com.parcelpath.parcel.dto;
import java.time.Instant;
import java.util.UUID;
public record PickupOtpResponse(String otp,Instant expiresAt,UUID parcelId){}

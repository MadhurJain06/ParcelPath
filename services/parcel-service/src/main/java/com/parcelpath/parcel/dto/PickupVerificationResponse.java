package com.parcelpath.parcel.dto;
import com.parcelpath.parcel.entity.ParcelStatus;
import java.time.Instant;
import java.util.UUID;
public record PickupVerificationResponse(UUID parcelId,ParcelStatus status,Instant collectedAt,UUID verifiedBy,long version){}

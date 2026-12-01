package com.parcelpath.parcel.dto;

import com.parcelpath.parcel.entity.Parcel;
import com.parcelpath.parcel.entity.ParcelStatus;

import java.time.Instant;
import java.util.UUID;

public record ParcelDetailsResponse(UUID id, String trackingCode, UUID studentId, String carrier,
                                    String carrierReference, String description, ParcelStatus status,
                                    Instant receivedAt, Instant readyAt, long version) {
    public static ParcelDetailsResponse from(Parcel parcel) {
        return new ParcelDetailsResponse(parcel.getId(), parcel.getTrackingCode(), parcel.getStudentId(),
                parcel.getCarrier(), parcel.getCarrierReference(), parcel.getDescription(), parcel.getStatus(),
                parcel.getReceivedAt(), parcel.getReadyAt(), parcel.getVersion());
    }
}

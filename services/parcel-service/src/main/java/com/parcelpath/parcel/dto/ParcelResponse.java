package com.parcelpath.parcel.dto;

import com.parcelpath.parcel.entity.Parcel;
import com.parcelpath.parcel.entity.ParcelStatus;

import java.time.Instant;
import java.util.UUID;

public record ParcelResponse(UUID id, String trackingCode, UUID studentId, ParcelStatus status,
                             Instant receivedAt, Instant readyAt, long version) {
    public static ParcelResponse from(Parcel parcel) {
        return new ParcelResponse(parcel.getId(), parcel.getTrackingCode(), parcel.getStudentId(),
                parcel.getStatus(), parcel.getReceivedAt(), parcel.getReadyAt(), parcel.getVersion());
    }
}

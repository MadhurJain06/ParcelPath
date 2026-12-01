package com.parcelpath.parcel.dto;

import com.parcelpath.parcel.entity.Parcel;
import com.parcelpath.parcel.entity.ParcelStatus;

import java.time.Instant;
import java.util.UUID;

public record ReadyResponse(UUID id, ParcelStatus status, Instant readyAt, long version) {
    public static ReadyResponse from(Parcel parcel) {
        return new ReadyResponse(parcel.getId(), parcel.getStatus(), parcel.getReadyAt(), parcel.getVersion());
    }
}

package com.parcelpath.parcel.dto;

import com.parcelpath.parcel.entity.Parcel;
import com.parcelpath.parcel.entity.ParcelStatus;

import java.time.Instant;
import java.util.UUID;

public record ParcelListItem(UUID id, String trackingCode, ParcelStatus status, Instant receivedAt) {
    public static ParcelListItem from(Parcel parcel) {
        return new ParcelListItem(parcel.getId(), parcel.getTrackingCode(), parcel.getStatus(), parcel.getReceivedAt());
    }
}

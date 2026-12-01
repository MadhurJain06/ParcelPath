package com.parcelpath.parcel.dto;

import com.parcelpath.parcel.entity.HistorySource;
import com.parcelpath.parcel.entity.ParcelStatus;
import com.parcelpath.parcel.entity.ParcelStatusHistory;

import java.time.Instant;
import java.util.UUID;

public record HistoryResponse(UUID id, ParcelStatus fromStatus, ParcelStatus toStatus, UUID changedBy,
                              Instant changedAt, HistorySource source, String reason) {
    public static HistoryResponse from(ParcelStatusHistory history) {
        return new HistoryResponse(history.getId(), history.getFromStatus(), history.getToStatus(),
                history.getChangedBy(), history.getChangedAt(), history.getSource(), history.getReason());
    }
}

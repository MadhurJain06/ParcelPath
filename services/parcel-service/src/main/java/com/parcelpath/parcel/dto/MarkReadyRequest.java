package com.parcelpath.parcel.dto;

import jakarta.validation.constraints.Size;

public record MarkReadyRequest(@Size(max = 1000) String reason) {
}

package com.parcelpath.parcel.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record ParcelRegistrationRequest(
        @NotNull UUID studentId,
        @Size(max = 200) String carrier,
        @Size(max = 200) String carrierReference,
        @Size(max = 1000) String description) {
}

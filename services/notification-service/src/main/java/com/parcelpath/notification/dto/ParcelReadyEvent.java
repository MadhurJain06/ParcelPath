package com.parcelpath.notification.dto;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
public record ParcelReadyEvent(@NotNull UUID eventId,@NotNull UUID parcelId,@NotNull UUID studentId,
                               @NotBlank @Size(max=64) String trackingCode) {}

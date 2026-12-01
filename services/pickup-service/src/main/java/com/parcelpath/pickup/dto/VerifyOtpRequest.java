package com.parcelpath.pickup.dto;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.util.UUID;
public record VerifyOtpRequest(@NotNull UUID parcelId, @NotNull UUID requestedBy,
                               @NotNull @Pattern(regexp="^[0-9]{6}$") String otp,
                               @NotBlank @jakarta.validation.constraints.Size(max=128) String idempotencyKey) {}

package com.parcelpath.pickup.dto;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
public record IssueOtpRequest(@NotNull UUID parcelId, @NotNull UUID studentId) {}

package com.parcelpath.pickup.dto;
import java.time.Instant;
import java.util.UUID;
public record IssueOtpResponse(String otp, Instant expiresAt, UUID parcelId) {}

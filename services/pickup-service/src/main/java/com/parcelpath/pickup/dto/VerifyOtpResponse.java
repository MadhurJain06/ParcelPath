package com.parcelpath.pickup.dto;
import java.util.UUID;
public record VerifyOtpResponse(boolean verified, String resultCode, UUID operationId) {}

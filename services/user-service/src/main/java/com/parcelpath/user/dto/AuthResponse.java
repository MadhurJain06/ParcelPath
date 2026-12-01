package com.parcelpath.user.dto;

public record AuthResponse(String accessToken, String tokenType, long expiresIn, AuthenticatedUser user) {

    @Override
    public String toString() {
        return "AuthResponse[accessToken=[REDACTED], tokenType=" + tokenType
                + ", expiresIn=" + expiresIn + ", user=" + user + "]";
    }
}

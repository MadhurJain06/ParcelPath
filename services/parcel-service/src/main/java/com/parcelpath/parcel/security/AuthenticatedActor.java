package com.parcelpath.parcel.security;

import com.parcelpath.parcel.entity.ParcelRole;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.UUID;

public record AuthenticatedActor(UUID id, ParcelRole role) {

    public static AuthenticatedActor from(JwtAuthenticationToken authentication) {
        return new AuthenticatedActor(UUID.fromString(authentication.getToken().getSubject()),
                ParcelRole.valueOf(authentication.getToken().getClaimAsString("role")));
    }
}

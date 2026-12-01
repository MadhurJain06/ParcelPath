package com.parcelpath.user.dto;

import com.parcelpath.user.entity.Role;
import com.parcelpath.user.entity.User;

import java.time.Instant;
import java.util.UUID;

public record UserResponse(
        UUID id,
        String universityId,
        String email,
        String displayName,
        Role role,
        boolean active,
        Instant createdAt,
        Instant updatedAt) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getUniversityId(), user.getEmail(),
                user.getDisplayName(), user.getRole(), user.isActive(),
                user.getCreatedAt(), user.getUpdatedAt());
    }
}

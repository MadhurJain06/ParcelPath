package com.parcelpath.user.dto;

import com.parcelpath.user.entity.Role;

import java.util.UUID;

public record AuthenticatedUser(UUID id, String displayName, Role role) {
}

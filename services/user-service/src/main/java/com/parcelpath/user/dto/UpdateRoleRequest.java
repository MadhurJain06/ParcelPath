package com.parcelpath.user.dto;

import com.parcelpath.user.entity.Role;
import jakarta.validation.constraints.NotNull;

public record UpdateRoleRequest(@NotNull Role role) {
}

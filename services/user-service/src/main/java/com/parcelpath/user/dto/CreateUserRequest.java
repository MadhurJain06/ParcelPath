package com.parcelpath.user.dto;

import com.parcelpath.user.entity.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateUserRequest(
        @NotBlank @Size(max = 64) String universityId,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(max = 160) String displayName,
        @NotBlank @Size(max = 72) String password,
        @NotNull Role role) {

    @Override
    public String toString() {
        return "CreateUserRequest[universityId=" + universityId + ", email=" + email
                + ", displayName=" + displayName + ", password=[REDACTED], role=" + role + "]";
    }
}

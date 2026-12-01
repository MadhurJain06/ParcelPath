package com.parcelpath.user.security;

import com.parcelpath.user.entity.Role;
import com.parcelpath.user.entity.User;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public final class UserPrincipal implements UserDetails {

    private final UUID id;
    private final String universityId;
    private final String displayName;
    private final String passwordHash;
    private final Role role;
    private final boolean active;

    private UserPrincipal(User user) {
        this.id = user.getId();
        this.universityId = user.getUniversityId();
        this.displayName = user.getDisplayName();
        this.passwordHash = user.getPasswordHash();
        this.role = user.getRole();
        this.active = user.isActive();
    }

    public static UserPrincipal from(User user) {
        return new UserPrincipal(user);
    }

    public UUID getId() {
        return id;
    }

    public Role getRole() {
        return role;
    }

    public String getDisplayName() {
        return displayName;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return universityId;
    }

    @Override
    public boolean isEnabled() {
        return active;
    }
}

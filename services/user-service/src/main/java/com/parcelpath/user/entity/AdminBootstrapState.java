package com.parcelpath.user.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "admin_bootstrap_state")
public class AdminBootstrapState {

    public static final short SINGLETON_ID = 1;

    @Id
    private Short id;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "admin_user_id")
    private UUID adminUserId;

    protected AdminBootstrapState() {
    }

    public boolean isCompleted() {
        return completedAt != null;
    }

    public void complete(UUID adminUserId) {
        this.adminUserId = adminUserId;
        this.completedAt = Instant.now();
    }

    public UUID getAdminUserId() {
        return adminUserId;
    }
}

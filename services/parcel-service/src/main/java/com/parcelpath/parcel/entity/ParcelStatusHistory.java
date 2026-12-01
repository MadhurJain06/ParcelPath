package com.parcelpath.parcel.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "parcel_status_history")
public class ParcelStatusHistory {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "parcel_id", nullable = false)
    private Parcel parcel;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", length = 32)
    private ParcelStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, length = 32)
    private ParcelStatus toStatus;

    @Column(name = "changed_by", nullable = false)
    private UUID changedBy;

    @Column(name = "changed_at", nullable = false)
    private Instant changedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private HistorySource source;

    @Column(columnDefinition = "text")
    private String reason;

    protected ParcelStatusHistory() {
    }

    public ParcelStatusHistory(UUID id, Parcel parcel, ParcelStatus fromStatus, ParcelStatus toStatus,
                               UUID changedBy, Instant changedAt, HistorySource source, String reason) {
        this.id = id;
        this.parcel = parcel;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.changedBy = changedBy;
        this.changedAt = changedAt;
        this.source = source;
        this.reason = reason;
    }

    @PrePersist
    void setTimestampIfMissing() {
        if (changedAt == null) changedAt = Instant.now();
        if (id == null) id = UUID.randomUUID();
    }

    public UUID getId() { return id; }
    public ParcelStatus getFromStatus() { return fromStatus; }
    public ParcelStatus getToStatus() { return toStatus; }
    public UUID getChangedBy() { return changedBy; }
    public Instant getChangedAt() { return changedAt; }
    public HistorySource getSource() { return source; }
    public String getReason() { return reason; }
}

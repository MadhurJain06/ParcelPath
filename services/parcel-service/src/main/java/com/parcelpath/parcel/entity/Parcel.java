package com.parcelpath.parcel.entity;

import com.parcelpath.parcel.exception.InvalidParcelStateException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "parcels")
public class Parcel {

    @Id
    private UUID id;

    @Column(name = "tracking_code", nullable = false, unique = true, length = 32)
    private String trackingCode;

    @Column(name = "student_id", nullable = false)
    private UUID studentId;

    @Column(columnDefinition = "text")
    private String carrier;

    @Column(name = "carrier_reference", columnDefinition = "text")
    private String carrierReference;

    @Column(columnDefinition = "text")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ParcelStatus status;

    @Column(name = "received_at", nullable = false)
    private Instant receivedAt;

    @Column(name = "ready_at")
    private Instant readyAt;

    @Version
    @Column(nullable = false)
    private long version;

    @Column(name = "created_by", nullable = false)
    private UUID createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Parcel() {
    }

    public Parcel(UUID id, String trackingCode, UUID studentId, String carrier,
                  String carrierReference, String description, UUID createdBy, Instant receivedAt) {
        this.id = id;
        this.trackingCode = trackingCode;
        this.studentId = studentId;
        this.carrier = carrier;
        this.carrierReference = carrierReference;
        this.description = description;
        this.createdBy = createdBy;
        this.receivedAt = receivedAt;
        this.status = ParcelStatus.RECEIVED;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        if (id == null) {
            id = UUID.randomUUID();
        }
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public void markReady(Instant at) {
        if (status != ParcelStatus.RECEIVED) {
            throw new InvalidParcelStateException("Only a RECEIVED parcel can be marked ready.");
        }
        status = ParcelStatus.AWAITING_PICKUP;
        readyAt = at;
    }

    public void markCollected(Instant at) {
        if (status != ParcelStatus.AWAITING_PICKUP) {
            throw new InvalidParcelStateException("Only an AWAITING_PICKUP parcel can be collected.");
        }
        status = ParcelStatus.COLLECTED;
    }

    public UUID getId() { return id; }
    public String getTrackingCode() { return trackingCode; }
    public UUID getStudentId() { return studentId; }
    public String getCarrier() { return carrier; }
    public String getCarrierReference() { return carrierReference; }
    public String getDescription() { return description; }
    public ParcelStatus getStatus() { return status; }
    public Instant getReceivedAt() { return receivedAt; }
    public Instant getReadyAt() { return readyAt; }
    public long getVersion() { return version; }
}

package com.parcelpath.parcel.entity;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
@Entity @Table(name="collections")
public class ParcelCollection {
    @Id private UUID id;
    @OneToOne(optional=false) @JoinColumn(name="parcel_id",nullable=false,unique=true) private Parcel parcel;
    @Column(name="student_id",nullable=false) private UUID studentId;
    @Column(name="verified_by",nullable=false) private UUID verifiedBy;
    @Column(name="collected_at",nullable=false) private Instant collectedAt;
    @Column(name="pickup_operation_id",nullable=false,unique=true) private UUID pickupOperationId;
    protected ParcelCollection(){}
    public ParcelCollection(UUID id,Parcel parcel,UUID studentId,UUID verifiedBy,Instant collectedAt,UUID operationId){this.id=id;this.parcel=parcel;this.studentId=studentId;this.verifiedBy=verifiedBy;this.collectedAt=collectedAt;this.pickupOperationId=operationId;}
}

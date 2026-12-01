package com.parcelpath.pickup.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity @Table(name="verification_operations", uniqueConstraints=@UniqueConstraint(name="uq_verification_operation", columnNames={"operation_scope","requested_by","idempotency_key"}))
public class VerificationOperation {
    @Id private UUID id;
    @Column(name="operation_scope",nullable=false,length=64) private String operationScope;
    @Column(name="requested_by",nullable=false) private UUID requestedBy;
    @Column(name="idempotency_key",nullable=false,length=128) private String idempotencyKey;
    @Column(name="request_fingerprint",nullable=false,length=64) private String requestFingerprint;
    @Column(name="otp_id") private UUID otpId;
    @Column(name="parcel_id",nullable=false) private UUID parcelId;
    @Column(nullable=false,length=16) private String outcome;
    @Column(name="result_code",nullable=false,length=32) private String resultCode;
    @Column(name="created_at",nullable=false) private Instant createdAt;
    @Column(name="completed_at",nullable=false) private Instant completedAt;
    protected VerificationOperation() {}
    public VerificationOperation(UUID id,String scope,UUID actor,String key,String fingerprint,UUID otpId,UUID parcelId,String outcome,String code,Instant now){
        this.id=id;this.operationScope=scope;this.requestedBy=actor;this.idempotencyKey=key;this.requestFingerprint=fingerprint;
        this.otpId=otpId;this.parcelId=parcelId;this.outcome=outcome;this.resultCode=code;this.createdAt=now;this.completedAt=now;
    }
    public UUID getId(){return id;} public String getRequestFingerprint(){return requestFingerprint;} public UUID getParcelId(){return parcelId;}
    public String getOutcome(){return outcome;} public String getResultCode(){return resultCode;}
}

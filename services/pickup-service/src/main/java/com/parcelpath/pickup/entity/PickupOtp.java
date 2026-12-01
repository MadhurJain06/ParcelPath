package com.parcelpath.pickup.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity @Table(name="pickup_otps")
public class PickupOtp {
    @Id private UUID id;
    @Column(name="parcel_id", nullable=false) private UUID parcelId;
    @Column(name="student_id", nullable=false) private UUID studentId;
    @Column(name="otp_digest", nullable=false) private byte[] otpDigest;
    @Column(name="response_ciphertext") private byte[] responseCiphertext;
    @Column(name="idempotency_key", nullable=false, length=128) private String idempotencyKey;
    @Column(name="request_fingerprint", nullable=false, length=64) private String requestFingerprint;
    @Column(name="created_at", nullable=false) private Instant createdAt;
    @Column(name="expires_at", nullable=false) private Instant expiresAt;
    @Column(name="failed_attempts", nullable=false) private int failedAttempts;
    @Enumerated(EnumType.STRING) @Column(nullable=false, length=16) private OtpStatus status;
    @Column(name="redeemed_at") private Instant redeemedAt;
    @Column(name="redeemed_by") private UUID redeemedBy;
    @Version @Column(nullable=false) private long version;

    protected PickupOtp() {}
    public PickupOtp(UUID id, UUID parcelId, UUID studentId, byte[] digest, byte[] ciphertext,
                     String key, String fingerprint, Instant createdAt, Instant expiresAt) {
        this.id=id; this.parcelId=parcelId; this.studentId=studentId; this.otpDigest=digest;
        this.responseCiphertext=ciphertext; this.idempotencyKey=key; this.requestFingerprint=fingerprint;
        this.createdAt=createdAt; this.expiresAt=expiresAt; this.status=OtpStatus.ACTIVE;
    }
    public void replace() { status=OtpStatus.REPLACED; responseCiphertext=null; }
    public void expire() { status=OtpStatus.EXPIRED; responseCiphertext=null; }
    public void fail() { failedAttempts++; if (failedAttempts >= 5) status=OtpStatus.LOCKED; }
    public void redeem(UUID actor, Instant at) { status=OtpStatus.REDEEMED; redeemedBy=actor; redeemedAt=at; responseCiphertext=null; }
    public UUID getId(){return id;} public UUID getParcelId(){return parcelId;} public UUID getStudentId(){return studentId;}
    public byte[] getOtpDigest(){return otpDigest;} public byte[] getResponseCiphertext(){return responseCiphertext;}
    public String getIdempotencyKey(){return idempotencyKey;} public String getRequestFingerprint(){return requestFingerprint;}
    public Instant getCreatedAt(){return createdAt;} public Instant getExpiresAt(){return expiresAt;}
    public int getFailedAttempts(){return failedAttempts;} public OtpStatus getStatus(){return status;}
}

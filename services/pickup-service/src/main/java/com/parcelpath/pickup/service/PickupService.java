package com.parcelpath.pickup.service;

import com.parcelpath.pickup.dto.*;
import com.parcelpath.pickup.entity.*;
import com.parcelpath.pickup.exception.PickupException;
import com.parcelpath.pickup.repository.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.UUID;
import java.security.SecureRandom;

@Service
public class PickupService {
    private final PickupOtpRepository otps; private final VerificationOperationRepository operations;
    private final PickupCryptography crypto; private final JdbcTemplate jdbc; private final Clock clock; private final SecureRandom random;
    private static final Duration OTP_TTL=Duration.ofMinutes(5);
    private static final Duration RESEND_COOLDOWN=Duration.ofSeconds(30);
    private static final int MAX_ATTEMPTS=5;
    public PickupService(PickupOtpRepository otps,VerificationOperationRepository operations,PickupCryptography crypto,JdbcTemplate jdbc,Clock clock,SecureRandom random){
        this.otps=otps;this.operations=operations;this.crypto=crypto;this.jdbc=jdbc;this.clock=clock;this.random=random;
    }
    @Transactional
    public IssueOtpResponse issue(IssueOtpRequest request,String key){
        if(key==null || key.isBlank() || key.length()>128) throw new PickupException(HttpStatus.BAD_REQUEST,"INVALID_IDEMPOTENCY_KEY","Idempotency-Key must contain between 1 and 128 characters.");
        lock("issue-key:"+request.studentId()+":"+key);
        lock("issue-parcel:"+request.parcelId());
        String fingerprint=crypto.fingerprint(request.parcelId()+"|"+request.studentId());
        var prior=otps.findByStudentIdAndIdempotencyKey(request.studentId(),key);
        if(prior.isPresent()){
            PickupOtp same=prior.get(); if(!same.getRequestFingerprint().equals(fingerprint)) throw conflict("Idempotency key was used with different request data.");
            if(same.getExpiresAt().isAfter(clock.instant()) && same.getResponseCiphertext()!=null) return decodeResponse(crypto.decrypt(same.getResponseCiphertext()));
            throw conflict("The original OTP issuance can no longer be replayed.");
        }
        var latest=otps.findTopByParcelIdOrderByCreatedAtDesc(request.parcelId());
        Instant now=clock.instant();
        if(latest.isPresent() && latest.get().getCreatedAt().plus(RESEND_COOLDOWN).isAfter(now)) throw new PickupException(HttpStatus.TOO_MANY_REQUESTS,"OTP_COOLDOWN","A new code can be issued after the resend cooldown.");
        PickupOtp active=otps.lockActive(request.parcelId()).orElse(null);
        if(active!=null){if(active.getExpiresAt().isAfter(now)) active.replace(); else active.expire();otps.saveAndFlush(active);}
        String code="%06d".formatted(random.nextInt(1_000_000)); Instant expires=now.plus(OTP_TTL); UUID id=UUID.randomUUID();
        IssueOtpResponse response=new IssueOtpResponse(code,expires,request.parcelId());
        try { byte[] cipher=crypto.encrypt(encodeResponse(response)); otps.saveAndFlush(new PickupOtp(id,request.parcelId(),request.studentId(),crypto.otpDigest(code),cipher,key,fingerprint,now,expires)); }
        catch (RuntimeException e) { throw e; }
        return response;
    }
    @Transactional
    public VerifyOtpResponse verify(VerifyOtpRequest request){
        lock("verify:"+request.requestedBy()+":"+request.idempotencyKey());
        String fingerprint=crypto.fingerprint(request.parcelId()+"|"+request.otp());
        var previous=operations.findByOperationScopeAndRequestedByAndIdempotencyKey("pickup.verify.v1",request.requestedBy(),request.idempotencyKey());
        if(previous.isPresent()){
            VerificationOperation op=previous.get(); if(!op.getRequestFingerprint().equals(fingerprint)) throw conflict("Idempotency key was used with a different verification request.");
            return new VerifyOtpResponse("SUCCESS".equals(op.getOutcome()),op.getResultCode(),op.getId());
        }
        Instant now=clock.instant(); PickupOtp otp=otps.lockActive(request.parcelId()).orElse(null); String code; boolean success=false;
        if(otp==null) {
            PickupOtp latest=otps.findTopByParcelIdOrderByCreatedAtDesc(request.parcelId()).orElse(null);
            code=latest!=null && latest.getStatus()==OtpStatus.LOCKED && latest.getExpiresAt().isAfter(now)
                    ? "OTP_LOCKED" : "OTP_NOT_ACTIVE";
        }
        else if(!otp.getExpiresAt().isAfter(now)){otp.expire();code="OTP_EXPIRED";}
        else if(otp.getFailedAttempts()>=MAX_ATTEMPTS){code="OTP_LOCKED";}
        else if(crypto.matches(request.otp(),otp.getOtpDigest())){otp.redeem(request.requestedBy(),now);success=true;code="OTP_VERIFIED";}
        else {otp.fail();code=otp.getStatus()==OtpStatus.LOCKED?"OTP_LOCKED":"OTP_INVALID";}
        if(otp!=null)otps.saveAndFlush(otp);
        VerificationOperation op=new VerificationOperation(UUID.randomUUID(),"pickup.verify.v1",request.requestedBy(),request.idempotencyKey(),fingerprint,otp==null?null:otp.getId(),request.parcelId(),success?"SUCCESS":"FAILURE",code,now);
        operations.saveAndFlush(op);
        return new VerifyOtpResponse(success,code,opId(op));
    }
    private UUID opId(VerificationOperation op){return op.getId();}
    private void lock(String value){jdbc.query("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", rs -> {}, value);}
    private String encodeResponse(IssueOtpResponse r){return r.otp()+"\n"+r.expiresAt()+"\n"+r.parcelId();}
    private IssueOtpResponse decodeResponse(String s){String[] p=s.split("\\n",-1);return new IssueOtpResponse(p[0],Instant.parse(p[1]),UUID.fromString(p[2]));}
    private PickupException conflict(String message){return new PickupException(HttpStatus.CONFLICT,"IDEMPOTENCY_CONFLICT",message);}
}

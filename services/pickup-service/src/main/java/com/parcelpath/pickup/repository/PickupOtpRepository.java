package com.parcelpath.pickup.repository;

import com.parcelpath.pickup.entity.PickupOtp;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.repository.query.Param;
import java.util.Optional;
import java.util.UUID;

public interface PickupOtpRepository extends JpaRepository<PickupOtp, UUID> {
    @Modifying
    @Query(value="UPDATE pickup_otps SET status=CASE WHEN status='ACTIVE' THEN 'EXPIRED' ELSE status END, response_ciphertext=NULL, version=version+1 WHERE expires_at <= CURRENT_TIMESTAMP AND (status='ACTIVE' OR response_ciphertext IS NOT NULL)",nativeQuery=true)
    int expireAndClearResponses();
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from PickupOtp o where o.parcelId=:parcelId and o.status='ACTIVE'")
    Optional<PickupOtp> lockActive(@Param("parcelId") UUID parcelId);
    Optional<PickupOtp> findTopByParcelIdOrderByCreatedAtDesc(UUID parcelId);
    Optional<PickupOtp> findByStudentIdAndIdempotencyKey(UUID studentId,String idempotencyKey);
}

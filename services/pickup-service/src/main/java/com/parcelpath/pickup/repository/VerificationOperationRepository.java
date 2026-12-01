package com.parcelpath.pickup.repository;
import com.parcelpath.pickup.entity.VerificationOperation;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;
public interface VerificationOperationRepository extends JpaRepository<VerificationOperation, UUID> {
    Optional<VerificationOperation> findByOperationScopeAndRequestedByAndIdempotencyKey(String scope, UUID requestedBy, String key);
}

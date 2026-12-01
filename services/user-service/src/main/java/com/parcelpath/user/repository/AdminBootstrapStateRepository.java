package com.parcelpath.user.repository;

import com.parcelpath.user.entity.AdminBootstrapState;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.repository.query.Param;

public interface AdminBootstrapStateRepository extends JpaRepository<AdminBootstrapState, Short> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select state from AdminBootstrapState state where state.id = :id")
    Optional<AdminBootstrapState> lockSingleton(@Param("id") Short id);
}

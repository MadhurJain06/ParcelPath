package com.parcelpath.parcel.repository;

import com.parcelpath.parcel.entity.ParcelStatusHistory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ParcelStatusHistoryRepository extends JpaRepository<ParcelStatusHistory, UUID> {

    Page<ParcelStatusHistory> findByParcel_Id(UUID parcelId, Pageable pageable);
}

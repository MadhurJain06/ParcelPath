package com.parcelpath.parcel.repository;
import com.parcelpath.parcel.entity.ParcelCollection;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;
public interface ParcelCollectionRepository extends JpaRepository<ParcelCollection,UUID>{}

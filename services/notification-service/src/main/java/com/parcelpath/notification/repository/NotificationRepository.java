package com.parcelpath.notification.repository;

import com.parcelpath.notification.entity.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;
import java.util.UUID;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {
    @Modifying
    @Query(value = "INSERT INTO notifications (id,recipient_student_id,source_event_id,type,title,message,parcel_id,created_at) VALUES (:id,:studentId,:eventId,'PARCEL_READY','Parcel ready for pickup','A parcel is ready at reception.',:parcelId,now()) ON CONFLICT (source_event_id) DO NOTHING", nativeQuery = true)
    int insertIfAbsent(@Param("id") UUID id,@Param("studentId") UUID studentId,@Param("eventId") UUID eventId,
                       @Param("parcelId") UUID parcelId);
    Page<Notification> findByRecipientStudentId(UUID studentId, Pageable pageable);
    Page<Notification> findByRecipientStudentIdAndReadAtIsNull(UUID studentId, Pageable pageable);
    Optional<Notification> findByIdAndRecipientStudentId(UUID id, UUID studentId);
}

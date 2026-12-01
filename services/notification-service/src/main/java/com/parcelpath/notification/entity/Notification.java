package com.parcelpath.notification.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "notifications")
public class Notification {
    @Id private UUID id;
    @Column(name = "recipient_student_id", nullable = false) private UUID recipientStudentId;
    @Column(name = "source_event_id", nullable = false, unique = true) private UUID sourceEventId;
    @Column(nullable = false, length = 32) private String type;
    @Column(nullable = false, length = 160) private String title;
    @Column(nullable = false, length = 500) private String message;
    @Column(name = "parcel_id", nullable = false) private UUID parcelId;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "read_at") private Instant readAt;

    protected Notification() {}
    public Notification(UUID id, UUID recipientStudentId, UUID sourceEventId, UUID parcelId, Instant createdAt) {
        this.id=id; this.recipientStudentId=recipientStudentId; this.sourceEventId=sourceEventId; this.parcelId=parcelId;
        this.createdAt=createdAt; this.type="PARCEL_READY"; this.title="Parcel ready for pickup";
        this.message="A parcel is ready at reception.";
    }
    public UUID getId(){return id;} public UUID getRecipientStudentId(){return recipientStudentId;}
    public UUID getSourceEventId(){return sourceEventId;} public String getType(){return type;}
    public String getTitle(){return title;} public String getMessage(){return message;} public UUID getParcelId(){return parcelId;}
    public Instant getCreatedAt(){return createdAt;} public Instant getReadAt(){return readAt;}
    public void markRead(Instant at){if(readAt==null)readAt=at;}
}

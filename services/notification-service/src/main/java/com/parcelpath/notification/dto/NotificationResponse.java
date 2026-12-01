package com.parcelpath.notification.dto;
import com.parcelpath.notification.entity.Notification;
import java.time.Instant;
import java.util.UUID;
public record NotificationResponse(UUID id, String type, String title, String message, UUID parcelId, Instant createdAt, Instant readAt) {
    public static NotificationResponse from(Notification n){return new NotificationResponse(n.getId(),n.getType(),n.getTitle(),n.getMessage(),n.getParcelId(),n.getCreatedAt(),n.getReadAt());}
}

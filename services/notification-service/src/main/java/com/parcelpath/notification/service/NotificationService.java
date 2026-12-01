package com.parcelpath.notification.service;

import com.parcelpath.notification.dto.*;
import com.parcelpath.notification.entity.Notification;
import com.parcelpath.notification.repository.NotificationRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.UUID;

@Service
public class NotificationService {
    private final NotificationRepository repository;
    public NotificationService(NotificationRepository repository){this.repository=repository;}
    @Transactional
    public void accept(ParcelReadyEvent event){
        repository.insertIfAbsent(UUID.randomUUID(),event.studentId(),event.eventId(),event.parcelId());
    }
    @Transactional(readOnly=true)
    public PageResponse<NotificationResponse> list(UUID studentId,int page,int size,boolean unread){
        var request=PageRequest.of(page,size,Sort.by(Sort.Direction.DESC,"createdAt").and(Sort.by(Sort.Direction.ASC,"id")));
        var result=unread?repository.findByRecipientStudentIdAndReadAtIsNull(studentId,request):repository.findByRecipientStudentId(studentId,request);
        return PageResponse.from(result,NotificationResponse::from);
    }
    @Transactional
    public NotificationResponse markRead(UUID id,UUID studentId){
        var n=repository.findByIdAndRecipientStudentId(id,studentId).orElseThrow(NotificationNotFoundException::new);
        n.markRead(Instant.now()); return NotificationResponse.from(n);
    }
}

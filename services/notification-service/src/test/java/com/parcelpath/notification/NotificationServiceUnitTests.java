package com.parcelpath.notification;

import com.parcelpath.notification.dto.ParcelReadyEvent;
import com.parcelpath.notification.repository.NotificationRepository;
import com.parcelpath.notification.service.NotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class NotificationServiceUnitTests {
    @Test void duplicateEventIsDeduplicatedAtomicallyByRepository(){
        var repo=mock(NotificationRepository.class); var service=new NotificationService(repo);
        UUID event=UUID.randomUUID(); service.accept(new ParcelReadyEvent(event,UUID.randomUUID(),UUID.randomUUID(),"PP-2026-000001"));
        verify(repo).insertIfAbsent(any(),any(),eq(event),any());
    }
    @Test void listScopesQueryToRecipientAndUnreadFilter(){
        var repo=mock(NotificationRepository.class); var service=new NotificationService(repo); UUID student=UUID.randomUUID();
        when(repo.findByRecipientStudentIdAndReadAtIsNull(eq(student),any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));
        assertEquals(0,service.list(student,0,20,true).totalItems());
        verify(repo).findByRecipientStudentIdAndReadAtIsNull(eq(student),any(Pageable.class));
    }
}

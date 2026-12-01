package com.parcelpath.parcel.service;

import tools.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationRegistry;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import java.sql.ResultSet;
import java.util.UUID;

@Component
public class NotificationOutboxDispatcher {
    private static final Logger log=LoggerFactory.getLogger(NotificationOutboxDispatcher.class);
    private static final int MAX_ATTEMPTS=5;
    private final JdbcTemplate jdbc; private final TransactionTemplate transactions; private final RestClient client;
    private final ObjectMapper mapper; private final String token; private final ObservationRegistry observations;

    public NotificationOutboxDispatcher(JdbcTemplate jdbc,TransactionTemplate transactions,RestClient notificationRestClient,
            ObjectMapper mapper,@Value("${parcelpath.internal.service-token}") String token, ObservationRegistry observations){
        this.jdbc=jdbc;this.transactions=transactions;this.client=notificationRestClient;this.mapper=mapper;this.token=token;this.observations=observations;
    }

    @Scheduled(fixedDelayString="${parcelpath.notification-outbox.poll-interval:1000}")
    public void dispatch(){
        for(int i=0;i<10;i++){
            Event event=transactions.execute(status->{
                var rows=jdbc.query("SELECT id,event_type,payload,attempt_count FROM notification_outbox WHERE delivered_at IS NULL AND attempt_count < ? AND COALESCE(next_attempt_at,created_at) <= now() ORDER BY created_at LIMIT 1 FOR UPDATE SKIP LOCKED",(rs,n)->new Event(rs.getObject("id",UUID.class),rs.getString("event_type"),rs.getString("payload"),rs.getInt("attempt_count")+1),MAX_ATTEMPTS);
                if(rows.isEmpty())return null;
                Event claimed=rows.getFirst();
                int delay=Math.min(30,1 << claimed.attempt());
                jdbc.update("UPDATE notification_outbox SET attempt_count=?, next_attempt_at=now() + (? * interval '1 second') WHERE id=?",claimed.attempt(),delay,claimed.id());
                return claimed;
            });
            if(event==null)return;
            Observation.createNotStarted("parcel.notification.outbox.delivery", observations)
                    .lowCardinalityKeyValue("event.type", event.type())
                    .observe(() -> deliver(event));
        }
    }

    private void deliver(Event event){
        try{
            var payload=mapper.readTree(event.payload());
            client.post().uri("/internal/v1/events/parcel-ready").header("X-ParcelPath-Service-Token",token)
                    .body(new ReadyEvent(event.id(),UUID.fromString(payload.get("parcelId").asText()),
                            UUID.fromString(payload.get("studentId").asText()),payload.get("trackingCode").asText()))
                    .retrieve().toBodilessEntity();
            jdbc.update("UPDATE notification_outbox SET delivered_at=now(),next_attempt_at=NULL,last_error=NULL WHERE id=?",event.id());
        }catch(Exception ex){
            String failure="DELIVERY_FAILED:"+ex.getClass().getSimpleName();
            jdbc.update("UPDATE notification_outbox SET last_error=? WHERE id=?",failure,event.id());
            if(event.attempt()>=MAX_ATTEMPTS)log.error("Notification outbox event {} exhausted {} delivery attempts",event.id(),MAX_ATTEMPTS);
            else log.warn("Notification outbox event {} delivery attempt {} failed",event.id(),event.attempt());
        }
    }
    private record Event(UUID id,String type,String payload,int attempt){}
    private record ReadyEvent(UUID eventId,UUID parcelId,UUID studentId,String trackingCode){}
}

package com.parcelpath.notification;

import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.parcelpath.notification.dto.ParcelReadyEvent;
import com.parcelpath.notification.service.NotificationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Testcontainers @SpringBootTest @AutoConfigureMockMvc @Import(NotificationServiceIntegrationTests.JwtTestConfiguration.class)
class NotificationServiceIntegrationTests {
    @TestConfiguration static class JwtTestConfiguration {
        @Bean JwtEncoder jwtEncoder(SecretKey jwtSecretKey){return new NimbusJwtEncoder(new ImmutableSecret<SecurityContext>(jwtSecretKey));}
    }
    static final String SECRET="MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";
    static final String SERVICE_TOKEN="notification-integration-service-token-32";
    @Container static final PostgreSQLContainer<?> DB=new PostgreSQLContainer<>(DockerImageName.parse("postgres:17")).withDatabaseName("notifications_test").withUsername("test").withPassword("testpass");
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r){r.add("spring.datasource.url",DB::getJdbcUrl);r.add("spring.datasource.username",DB::getUsername);r.add("spring.datasource.password",DB::getPassword);r.add("parcelpath.security.jwt.secret-base64",()->SECRET);r.add("parcelpath.security.jwt.issuer",()->"http://parcelpath.test/user-service");r.add("parcelpath.security.jwt.audience",()->"parcelpath-test-api");r.add("parcelpath.internal.service-token",()->SERVICE_TOKEN);}
    @Autowired MockMvc mvc; @Autowired JwtEncoder encoder; @Autowired JdbcTemplate jdbc; @Autowired NotificationService service;
    UUID student,other,parcel,event;
    @BeforeEach void reset(){jdbc.update("DELETE FROM notifications");student=UUID.randomUUID();other=UUID.randomUUID();parcel=UUID.randomUUID();event=UUID.randomUUID();}

    @Test void deliveryDeduplicatesEventAndStudentCanReadOwnOnly() throws Exception {
        String body="{\"eventId\":\"%s\",\"parcelId\":\"%s\",\"studentId\":\"%s\",\"trackingCode\":\"PP-2026-000001\"}".formatted(event,parcel,student);
        for(int i=0;i<2;i++)mvc.perform(post("/internal/v1/events/parcel-ready").header("X-ParcelPath-Service-Token",SERVICE_TOKEN)
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isNoContent());
        assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM notifications WHERE source_event_id=?",Integer.class,event));
        mvc.perform(get("/api/v1/notifications").header("Authorization",bearer(student,"STUDENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(1)).andExpect(jsonPath("$.items[0].parcelId").value(parcel.toString()));
        mvc.perform(get("/api/v1/notifications").header("Authorization",bearer(other,"STUDENT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(0));
        UUID id=jdbc.queryForObject("SELECT id FROM notifications WHERE source_event_id=?",UUID.class,event);
        mvc.perform(patch("/api/v1/notifications/{id}/read",id).header("Authorization",bearer(other,"STUDENT")))
                .andExpect(status().isNotFound());
    }
    @Test void readAndUnreadTransitionsAreRepeatableAndInternalTokenRequired() throws Exception {
        service.accept(new ParcelReadyEvent(event,parcel,student,"PP-2026-000001"));
        String body="{\"eventId\":\"%s\",\"parcelId\":\"%s\",\"studentId\":\"%s\",\"trackingCode\":\"PP-2026-000002\"}".formatted(UUID.randomUUID(),parcel,student);
        mvc.perform(post("/internal/v1/events/parcel-ready").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/internal/v1/events/parcel-ready").contentType(MediaType.APPLICATION_JSON).content(body).header("X-ParcelPath-Service-Token","wrong"))
                .andExpect(status().isUnauthorized());
        UUID id=jdbc.queryForObject("SELECT id FROM notifications WHERE source_event_id=?",UUID.class,event);
        mvc.perform(get("/api/v1/notifications/unread").header("Authorization",bearer(student,"STUDENT"))).andExpect(jsonPath("$.totalItems").value(1));
        mvc.perform(patch("/api/v1/notifications/{id}/read",id).header("Authorization",bearer(student,"STUDENT"))).andExpect(status().isOk()).andExpect(jsonPath("$.readAt").isNotEmpty());
        mvc.perform(patch("/api/v1/notifications/{id}/read",id).header("Authorization",bearer(student,"STUDENT"))).andExpect(status().isOk());
        mvc.perform(get("/api/v1/notifications/unread").header("Authorization",bearer(student,"STUDENT"))).andExpect(jsonPath("$.totalItems").value(0));
    }
    @Test void notificationApiRequiresStudentRole() throws Exception {
        mvc.perform(get("/api/v1/notifications")).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(get("/api/v1/notifications").header("Authorization",bearer(UUID.randomUUID(),"RECEPTIONIST")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
    private String bearer(UUID subject,String role){Instant now=Instant.now();var claims=JwtClaimsSet.builder().issuer("http://parcelpath.test/user-service").subject(subject.toString()).audience(List.of("parcelpath-test-api")).issuedAt(now).expiresAt(now.plusSeconds(300)).claim("role",role).build();return "Bearer "+encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).type("JWT").build(),claims)).getTokenValue();}
}

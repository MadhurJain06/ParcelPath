package com.parcelpath.parcel;

import com.parcelpath.parcel.dto.MarkReadyRequest;
import com.parcelpath.parcel.dto.ParcelRegistrationRequest;
import com.parcelpath.parcel.entity.ParcelRole;
import com.parcelpath.parcel.entity.ParcelStatus;
import com.parcelpath.parcel.exception.InvalidParcelStateException;
import com.parcelpath.parcel.security.AuthenticatedActor;
import com.parcelpath.parcel.service.ParcelService;
import com.parcelpath.parcel.service.NotificationOutboxDispatcher;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Import;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.SecretKey;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
@Import({ParcelServiceIntegrationTests.JwtTestConfiguration.class,ParcelServiceIntegrationTests.PickupClientTestConfiguration.class})
class ParcelServiceIntegrationTests {

    @TestConfiguration
    static class JwtTestConfiguration {
        @Bean
        JwtEncoder jwtEncoder(SecretKey jwtSecretKey) {
            return new NimbusJwtEncoder(new ImmutableSecret<SecurityContext>(jwtSecretKey));
        }
    }

    @TestConfiguration
    static class PickupClientTestConfiguration {
        @Bean RestClient.Builder pickupTestRestClientBuilder(){return RestClient.builder().baseUrl("http://pickup.test");}
        @Bean MockRestServiceServer pickupMockServer(RestClient.Builder builder){return MockRestServiceServer.bindTo(builder).build();}
        @Bean @Primary RestClient pickupTestClient(RestClient.Builder builder,MockRestServiceServer server){return builder.build();}
    }

    private static final String JWT_SECRET = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";
    private static final String IDEMPOTENCY_SECRET = "cGFyY2VscGF0aC1wYXJjZWwtaWRlbXBvdGVuY3kta2V5LXRlc3QtMDEyMzQ1Ng==";

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>(DockerImageName.parse("postgres:17"))
            .withDatabaseName("parcelpath_parcels_test")
            .withUsername("parcel_test")
            .withPassword("parcel_test_password");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("parcelpath.security.jwt.secret-base64", () -> JWT_SECRET);
        registry.add("parcelpath.security.jwt.issuer", () -> "http://parcelpath.test/user-service");
        registry.add("parcelpath.security.jwt.audience", () -> "parcelpath-test-api");
        registry.add("parcelpath.idempotency.hmac-secret-base64", () -> IDEMPOTENCY_SECRET);
        registry.add("parcelpath.internal.service-token", () -> "parcel-test-internal-service-token-value");
        registry.add("parcelpath.notification-outbox.poll-interval", () -> "60000");
    }

    @Autowired MockMvc mockMvc;
    @Autowired JwtEncoder jwtEncoder;
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired ParcelService parcelService;
    @Autowired MockRestServiceServer pickupMockServer;
    @Autowired NotificationOutboxDispatcher notificationOutboxDispatcher;

    private UUID studentId;
    private UUID receptionistId;
    private UUID otherStudentId;

    @BeforeEach
    void cleanDatabase() {
        pickupMockServer.reset();
        jdbcTemplate.update("DELETE FROM collections");
        jdbcTemplate.update("DELETE FROM notification_outbox");
        jdbcTemplate.update("DELETE FROM parcel_status_history");
        jdbcTemplate.update("DELETE FROM request_idempotency");
        jdbcTemplate.update("DELETE FROM parcels");
        studentId = UUID.randomUUID();
        receptionistId = UUID.randomUUID();
        otherStudentId = UUID.randomUUID();
    }

    @Test
    void migrationCreatesParcelHistoryOutboxAndIdempotencyTables() {
        assertEquals(4, jdbcTemplate.queryForObject("""
                SELECT count(*) FROM information_schema.tables
                WHERE table_schema = 'public'
                  AND table_name IN ('parcels', 'parcel_status_history', 'notification_outbox', 'request_idempotency')
                """, Integer.class));
        assertEquals(1, jdbcTemplate.queryForObject("SELECT count(*) FROM information_schema.tables WHERE table_schema='public' AND table_name='collections'", Integer.class));
    }

    @Test
    void registrationStoresReceivedHistoryAndUsesJwtActor() throws Exception {
        mockMvc.perform(post("/api/v1/parcels")
                        .header("Authorization", bearer(receptionistId, ParcelRole.RECEPTIONIST))
                        .header("Idempotency-Key", "intake-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson(studentId, "Campus Post")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.studentId").value(studentId.toString()))
                .andExpect(jsonPath("$.status").value("RECEIVED"))
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.trackingCode").value(org.hamcrest.Matchers.startsWith("PP-")))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        UUID createdBy = jdbcTemplate.queryForObject("SELECT created_by FROM parcels WHERE student_id = ?",
                UUID.class, studentId);
        assertEquals(receptionistId, createdBy);
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT count(*) FROM parcel_status_history WHERE to_status = 'RECEIVED'", Integer.class));
        assertEquals(0, jdbcTemplate.queryForObject("SELECT count(*) FROM notification_outbox", Integer.class));
    }

    @Test
    void registrationIdempotencyReplaysSameBodyAndRejectsDifferentBody() throws Exception {
        String token = bearer(receptionistId, ParcelRole.RECEPTIONIST);
        String first = mockMvc.perform(post("/api/v1/parcels").header("Authorization", token)
                        .header("Idempotency-Key", "same-key")
                        .contentType(MediaType.APPLICATION_JSON).content(registerJson(studentId, "Carrier")))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();

        mockMvc.perform(post("/api/v1/parcels").header("Authorization", token)
                        .header("Idempotency-Key", "same-key")
                        .contentType(MediaType.APPLICATION_JSON).content(registerJson(studentId, "Carrier")))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(extractId(first)));

        mockMvc.perform(post("/api/v1/parcels").header("Authorization", token)
                        .header("Idempotency-Key", "same-key")
                        .contentType(MediaType.APPLICATION_JSON).content(registerJson(studentId, "Another Carrier")))
                .andExpect(status().isConflict());
        assertEquals(1, jdbcTemplate.queryForObject("SELECT count(*) FROM parcels", Integer.class));

        mockMvc.perform(post("/api/v1/parcels").header("Authorization", bearer(UUID.randomUUID(), ParcelRole.ADMIN))
                        .header("Idempotency-Key", "same-key")
                        .contentType(MediaType.APPLICATION_JSON).content(registerJson(otherStudentId, "Carrier")))
                .andExpect(status().isCreated());
        assertEquals(2, jdbcTemplate.queryForObject("SELECT count(*) FROM parcels", Integer.class));
    }

    @Test
    void rolesOwnershipAndStudentListAreEnforced() throws Exception {
        String created = register(studentId, receptionistId, "ownership-key");
        UUID parcelId = UUID.fromString(extractId(created));
        String studentToken = bearer(studentId, ParcelRole.STUDENT);

        mockMvc.perform(get("/api/v1/parcels/my").header("Authorization", studentToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(1));
        mockMvc.perform(get("/api/v1/parcels/{id}", parcelId).header("Authorization", studentToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.studentId").value(studentId.toString()));
        mockMvc.perform(get("/api/v1/parcels/{id}", parcelId)
                        .header("Authorization", bearer(otherStudentId, ParcelRole.STUDENT)))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/parcels").header("Authorization", studentToken)
                        .header("Idempotency-Key", "student-create")
                        .contentType(MediaType.APPLICATION_JSON).content(registerJson(studentId, "Carrier")))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/v1/parcels/{id}/ready", parcelId)
                        .header("Authorization", studentToken).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/parcels")
                        .header("Idempotency-Key", "unauthenticated")
                        .contentType(MediaType.APPLICATION_JSON).content(registerJson(studentId, "Carrier")))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/parcels").header("Authorization", studentToken)
                        .param("studentId", otherStudentId.toString()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void publicPickupRoutesEnforceStudentAndStaffRolesAtParcelBoundary() throws Exception {
        UUID parcelId=UUID.randomUUID();
        mockMvc.perform(post("/api/v1/parcels/{id}/pickup-otp",parcelId)
                        .header("Authorization",bearer(receptionistId,ParcelRole.RECEPTIONIST))
                        .header("Idempotency-Key","otp-role-check"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/parcels/{id}/pickup-verifications",parcelId)
                        .header("Authorization",bearer(studentId,ParcelRole.STUDENT))
                        .header("Idempotency-Key","verify-role-check")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"otp\":\"123456\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/parcels/{id}/pickup-otp",parcelId)
                        .header("Idempotency-Key","otp-no-auth"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void studentCanRequestOtpOnlyForOwnedReadyParcel() throws Exception {
        UUID parcelId=UUID.fromString(extractId(register(studentId,receptionistId,"pickup-issue-create")));
        parcelService.markReady(parcelId,new MarkReadyRequest(null),null,new AuthenticatedActor(receptionistId,ParcelRole.RECEPTIONIST));
        pickupMockServer.expect(requestTo("http://pickup.test/internal/v1/otp/issue"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(header("X-ParcelPath-Service-Token","parcel-test-internal-service-token-value"))
                .andExpect(header("Idempotency-Key","student-issue-key"))
                .andExpect(content().json("{\"parcelId\":\"%s\",\"studentId\":\"%s\"}".formatted(parcelId,studentId)))
                .andRespond(withSuccess("{\"otp\":\"483921\",\"expiresAt\":\"2026-12-02T10:00:00Z\",\"parcelId\":\"%s\"}".formatted(parcelId),MediaType.APPLICATION_JSON));
        mockMvc.perform(post("/api/v1/parcels/{id}/pickup-otp",parcelId)
                        .header("Authorization",bearer(studentId,ParcelRole.STUDENT)).header("Idempotency-Key","student-issue-key"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.otp").value("483921"));
        pickupMockServer.verify();
        mockMvc.perform(post("/api/v1/parcels/{id}/pickup-otp",parcelId)
                        .header("Authorization",bearer(otherStudentId,ParcelRole.STUDENT)).header("Idempotency-Key","wrong-owner-key"))
                .andExpect(status().isNotFound());
    }

    @Test
    void successfulPickupVerificationCommitsCollectionAndSameKeyReplay() throws Exception {
        UUID parcelId=UUID.fromString(extractId(register(studentId,receptionistId,"pickup-verify-create")));
        parcelService.markReady(parcelId,new MarkReadyRequest(null),null,new AuthenticatedActor(receptionistId,ParcelRole.RECEPTIONIST));
        UUID operationId=UUID.randomUUID();
        pickupMockServer.expect(requestTo("http://pickup.test/internal/v1/otp/verify"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(header("X-ParcelPath-Service-Token","parcel-test-internal-service-token-value"))
                .andExpect(content().json("{\"parcelId\":\"%s\",\"requestedBy\":\"%s\",\"otp\":\"483921\",\"idempotencyKey\":\"verify-key\"}".formatted(parcelId,receptionistId)))
                .andRespond(withSuccess("{\"verified\":true,\"resultCode\":\"OTP_VERIFIED\",\"operationId\":\"%s\"}".formatted(operationId),MediaType.APPLICATION_JSON));
        String url="/api/v1/parcels/{id}/pickup-verifications";
        String token=bearer(receptionistId,ParcelRole.RECEPTIONIST);
        String body="{\"otp\":\"483921\"}";
        mockMvc.perform(post(url,parcelId).header("Authorization",token).header("Idempotency-Key","verify-key")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COLLECTED"));
        pickupMockServer.verify();
        mockMvc.perform(post(url,parcelId).header("Authorization",token).header("Idempotency-Key","verify-key")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COLLECTED"));
        assertEquals("COLLECTED",jdbcTemplate.queryForObject("SELECT status FROM parcels WHERE id=?",String.class,parcelId));
        assertEquals(1,jdbcTemplate.queryForObject("SELECT count(*) FROM collections WHERE parcel_id=? AND pickup_operation_id=?",Integer.class,parcelId,operationId));
        assertEquals(1,jdbcTemplate.queryForObject("SELECT count(*) FROM parcel_status_history WHERE parcel_id=? AND to_status='COLLECTED'",Integer.class,parcelId));
    }

    @Test
    void jwtMustMatchUserServiceIssuerAudienceAndRoleContract() throws Exception {
        String body = registerJson(studentId, "Carrier");
        String key = "bad-token";
        mockMvc.perform(post("/api/v1/parcels").header("Authorization", bearer(
                                receptionistId, "http://untrusted.test", "parcelpath-test-api", "RECEPTIONIST"))
                        .header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/parcels").header("Authorization", bearer(
                                receptionistId, "http://parcelpath.test/user-service", "wrong-audience", "RECEPTIONIST"))
                        .header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/parcels").header("Authorization", bearer(
                                receptionistId, "http://parcelpath.test/user-service", "parcelpath-test-api", "UNKNOWN"))
                        .header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        assertEquals(0, jdbcTemplate.queryForObject("SELECT count(*) FROM parcels", Integer.class));
    }

    @Test
    void requiredStudentUuidAndOptionalFieldLimitsAreValidated() throws Exception {
        String token = bearer(receptionistId, ParcelRole.RECEPTIONIST);
        mockMvc.perform(post("/api/v1/parcels").header("Authorization", token).header("Idempotency-Key", "invalid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"carrier\":\"Carrier\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mockMvc.perform(post("/api/v1/parcels").header("Authorization", token).header("Idempotency-Key", "too-long")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studentId\":\"%s\",\"description\":\"%s\"}"
                                .formatted(studentId, "x".repeat(1001))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        assertEquals(0, jdbcTemplate.queryForObject("SELECT count(*) FROM parcels", Integer.class));
    }

    @Test
    void readyTransitionWritesHistoryAndOutboxAndRejectsRepeat() throws Exception {
        UUID parcelId = UUID.fromString(extractId(register(studentId, receptionistId, "ready-create")));
        String token = bearer(receptionistId, ParcelRole.RECEPTIONIST);

        mockMvc.perform(patch("/api/v1/parcels/{id}/ready", parcelId)
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"sorted\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AWAITING_PICKUP"))
                .andExpect(jsonPath("$.version").value(1));

        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT count(*) FROM parcel_status_history WHERE parcel_id = ? AND to_status = 'AWAITING_PICKUP'",
                Integer.class, parcelId));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT count(*) FROM notification_outbox WHERE aggregate_id = ? AND event_type = 'PARCEL_READY'",
                Integer.class, parcelId));
        mockMvc.perform(get("/api/v1/parcels/{id}/history", parcelId).header("Authorization", token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].toStatus").value("RECEIVED"))
                .andExpect(jsonPath("$.items[1].toStatus").value("AWAITING_PICKUP"));
        mockMvc.perform(patch("/api/v1/parcels/{id}/ready", parcelId)
                        .header("Authorization", token).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isConflict());
        assertEquals(2, jdbcTemplate.queryForObject(
                "SELECT count(*) FROM parcel_status_history WHERE parcel_id = ?", Integer.class, parcelId));
    }

    @Test
    void notificationOutboxRetriesFailedDeliveryAfterBackoff() throws Exception {
        UUID parcelId=UUID.fromString(extractId(register(studentId,receptionistId,"outbox-retry")));
        mockMvc.perform(patch("/api/v1/parcels/{id}/ready",parcelId)
                .header("Authorization",bearer(receptionistId,ParcelRole.RECEPTIONIST))
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk());

        notificationOutboxDispatcher.dispatch();
        assertEquals(1,jdbcTemplate.queryForObject("SELECT attempt_count FROM notification_outbox WHERE aggregate_id=?",Integer.class,parcelId));
        assertEquals(0,jdbcTemplate.queryForObject("SELECT count(*) FROM notification_outbox WHERE aggregate_id=? AND delivered_at IS NOT NULL",Integer.class,parcelId));
        assertTrue(jdbcTemplate.queryForObject("SELECT next_attempt_at > now() FROM notification_outbox WHERE aggregate_id=?",Boolean.class,parcelId));
        notificationOutboxDispatcher.dispatch();
        assertEquals(1,jdbcTemplate.queryForObject("SELECT attempt_count FROM notification_outbox WHERE aggregate_id=?",Integer.class,parcelId));
    }

    @Test
    void readyIdempotencyReplaysSameResultAndRejectsChangedReason() throws Exception {
        UUID parcelId = UUID.fromString(extractId(register(studentId, receptionistId, "ready-idem-create")));
        String token = bearer(receptionistId, ParcelRole.RECEPTIONIST);
        String url = "/api/v1/parcels/{id}/ready";

        mockMvc.perform(patch(url, parcelId).header("Authorization", token).header("Idempotency-Key", "ready-key")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"sorted\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("AWAITING_PICKUP"));
        mockMvc.perform(patch(url, parcelId).header("Authorization", token).header("Idempotency-Key", "ready-key")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"sorted\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("AWAITING_PICKUP"));
        mockMvc.perform(patch(url, parcelId).header("Authorization", token).header("Idempotency-Key", "ready-key")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"different\"}"))
                .andExpect(status().isConflict());
        assertEquals(2, jdbcTemplate.queryForObject(
                "SELECT count(*) FROM parcel_status_history WHERE parcel_id = ?", Integer.class, parcelId));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT count(*) FROM notification_outbox WHERE aggregate_id = ?", Integer.class, parcelId));
    }

    @Test
    void concurrentSameKeyRegistrationsCreateOneParcel() throws Exception {
        int callers = 8;
        CountDownLatch ready = new CountDownLatch(callers);
        CountDownLatch start = new CountDownLatch(1);
        AuthenticatedActor actor = new AuthenticatedActor(receptionistId, ParcelRole.RECEPTIONIST);
        ParcelRegistrationRequest request = new ParcelRegistrationRequest(studentId, "Carrier", null, "Box");
        try (var executor = Executors.newFixedThreadPool(callers)) {
            var results = java.util.stream.IntStream.range(0, callers).mapToObj(index -> executor.submit(() -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Start timeout.");
                return parcelService.register(request, "concurrent-key", actor).body();
            })).toList();
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            UUID expected = results.getFirst().get(30, TimeUnit.SECONDS).id();
            for (var result : results) assertEquals(expected, result.get(30, TimeUnit.SECONDS).id());
        }
        assertEquals(1, jdbcTemplate.queryForObject("SELECT count(*) FROM parcels", Integer.class));
        assertEquals(1, jdbcTemplate.queryForObject("SELECT count(*) FROM parcel_status_history", Integer.class));
    }

    @Test
    void concurrentReadyAttemptsCommitExactlyOneTransition() throws Exception {
        UUID parcelId = UUID.fromString(extractId(register(studentId, receptionistId, "ready-race")));
        int callers = 8;
        CountDownLatch ready = new CountDownLatch(callers);
        CountDownLatch start = new CountDownLatch(1);
        var actors = java.util.stream.IntStream.range(0, callers)
                .mapToObj(i -> new AuthenticatedActor(UUID.randomUUID(), ParcelRole.RECEPTIONIST)).toList();
        try (var executor = Executors.newFixedThreadPool(callers)) {
            var results = java.util.stream.IntStream.range(0, callers).mapToObj(index -> executor.submit(() -> {
                ready.countDown();
                if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Start timeout.");
                try {
                    parcelService.markReady(parcelId, new MarkReadyRequest(null), null, actors.get(index));
                    return true;
                } catch (RuntimeException exception) {
                    if (exception instanceof InvalidParcelStateException
                            || exception instanceof OptimisticLockingFailureException) return false;
                    throw exception;
                }
            })).toList();
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            int successes = 0;
            for (var result : results) if (result.get(30, TimeUnit.SECONDS)) successes++;
            assertEquals(1, successes);
        }
        assertEquals(2, jdbcTemplate.queryForObject(
                "SELECT count(*) FROM parcel_status_history WHERE parcel_id = ?", Integer.class, parcelId));
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT count(*) FROM notification_outbox WHERE aggregate_id = ?", Integer.class, parcelId));
    }

    private String register(UUID targetStudent, UUID actorId, String key) throws Exception {
        return mockMvc.perform(post("/api/v1/parcels")
                        .header("Authorization", bearer(actorId, ParcelRole.RECEPTIONIST))
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON).content(registerJson(targetStudent, "Campus Post")))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    }

    private String bearer(UUID subject, ParcelRole role) {
        return bearer(subject, "http://parcelpath.test/user-service", "parcelpath-test-api", role.name());
    }

    private String bearer(UUID subject, String issuer, String audience, String role) {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer(issuer)
                .subject(subject.toString()).audience(List.of(audience))
                .issuedAt(now).expiresAt(now.plusSeconds(300)).claim("role", role).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).type("JWT").build(), claims)).getTokenValue();
        return "Bearer " + token;
    }

    private String registerJson(UUID targetStudent, String carrier) {
        return "{\"studentId\":\"%s\",\"carrier\":\"%s\",\"carrierReference\":\"R-1\",\"description\":\"Small parcel\"}"
                .formatted(targetStudent, carrier);
    }

    private String extractId(String response) {
        Matcher matcher = Pattern.compile("\\\"id\\\":\\\"([^\\\"]+)\\\"").matcher(response);
        if (!matcher.find()) throw new AssertionError("Response did not include parcel id.");
        return matcher.group(1);
    }
}

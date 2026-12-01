package com.parcelpath.pickup;

import com.parcelpath.pickup.dto.IssueOtpRequest;
import com.parcelpath.pickup.dto.IssueOtpResponse;
import com.parcelpath.pickup.dto.VerifyOtpRequest;
import com.parcelpath.pickup.dto.VerifyOtpResponse;
import com.parcelpath.pickup.entity.PickupOtp;
import com.parcelpath.pickup.entity.OtpStatus;
import com.parcelpath.pickup.repository.PickupOtpRepository;
import com.parcelpath.pickup.service.PickupCryptography;
import com.parcelpath.pickup.service.PickupService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
class PickupServiceIntegrationTests {
    private static final String OTP_KEY="MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";
    private static final String ENC_KEY="YWJjZGVmZ2hpamtsbW5vcHFyc3R1dnd4eXowMTIzNDU=";
    private static final String IDEM_KEY="aWRlbXBvdGVuY3kta2V5LXRlc3QtMDEyMzQ1Njc4OWFiY2RlZg==";
    @Container static final PostgreSQLContainer<?> DB=new PostgreSQLContainer<>(DockerImageName.parse("postgres:17")).withDatabaseName("pickup_test").withUsername("pickup_test").withPassword("pickup_test_password");
    @DynamicPropertySource static void properties(DynamicPropertyRegistry r){r.add("spring.datasource.url",DB::getJdbcUrl);r.add("spring.datasource.username",DB::getUsername);r.add("spring.datasource.password",DB::getPassword);r.add("parcelpath.pickup.otp.hmac-secret-base64",()->OTP_KEY);r.add("parcelpath.pickup.otp.encryption-key-base64",()->ENC_KEY);r.add("parcelpath.pickup.idempotency.hmac-secret-base64",()->IDEM_KEY);r.add("parcelpath.internal.service-token",()->"test-internal-service-token-value-at-least-32");}
    @Autowired PickupService service; @Autowired PickupOtpRepository otps; @Autowired PickupCryptography crypto; @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mockMvc;
    private UUID parcel,student,staff;
    @BeforeEach void clean(){jdbc.update("DELETE FROM verification_operations");jdbc.update("DELETE FROM pickup_otps");parcel=UUID.randomUUID();student=UUID.randomUUID();staff=UUID.randomUUID();}
    @Test void migrationCreatesOwnedTables(){assertEquals(2,jdbc.queryForObject("SELECT count(*) FROM information_schema.tables WHERE table_schema='public' AND table_name IN ('pickup_otps','verification_operations')",Integer.class));}
    @Test void internalRoutesRequireServiceCredentialAndValidateOtpShape() throws Exception {mockMvc.perform(post("/internal/v1/otp/verify").header("X-ParcelPath-Service-Token","wrong").contentType(MediaType.APPLICATION_JSON).content("{\"parcelId\":\"%s\",\"requestedBy\":\"%s\",\"otp\":\"123456\",\"idempotencyKey\":\"x\"}".formatted(UUID.randomUUID(),UUID.randomUUID()))).andExpect(status().isUnauthorized());mockMvc.perform(post("/internal/v1/otp/verify").header("X-ParcelPath-Service-Token","test-internal-service-token-value-at-least-32").contentType(MediaType.APPLICATION_JSON).content("{\"parcelId\":\"%s\",\"requestedBy\":\"%s\",\"otp\":\"bad\",\"idempotencyKey\":\"x\"}".formatted(UUID.randomUUID(),UUID.randomUUID()))).andExpect(status().isBadRequest());}
    @Test void storesOnlyDigestAndSupportsSameKeyIssueReplay(){IssueOtpResponse first=service.issue(new IssueOtpRequest(parcel,student),"issue-1");IssueOtpResponse retry=service.issue(new IssueOtpRequest(parcel,student),"issue-1");assertEquals(first,retry);assertTrue(first.otp().matches("[0-9]{6}"));PickupOtp stored=otps.findAll().getFirst();assertNotEquals(first.otp(),new String(stored.getOtpDigest()));assertTrue(stored.getResponseCiphertext().length>0);assertEquals(OtpStatus.ACTIVE,stored.getStatus());}
    @Test void wrongCodeCountsAttemptsAndLocksAfterFive(){service.issue(new IssueOtpRequest(parcel,student),"issue-1");VerifyOtpResponse last=null;for(int i=1;i<=5;i++)last=service.verify(new VerifyOtpRequest(parcel,staff,"000000",UUID.randomUUID().toString()));assertFalse(last.verified());assertEquals("OTP_LOCKED",last.resultCode());assertEquals(OtpStatus.LOCKED,otps.findAll().getFirst().getStatus());}
    @Test void expiresOtpAndRejectsIt(){IssueOtpResponse issued=service.issue(new IssueOtpRequest(parcel,student),"issue-1");jdbc.update("UPDATE pickup_otps SET expires_at=? WHERE parcel_id=?",java.sql.Timestamp.from(Instant.now().minusSeconds(1)),parcel);VerifyOtpResponse result=service.verify(new VerifyOtpRequest(parcel,staff,issued.otp(),"expired-1"));assertFalse(result.verified());assertEquals("OTP_EXPIRED",result.resultCode());assertEquals(OtpStatus.EXPIRED,otps.findAll().getFirst().getStatus());}
    @Test void successfulCodeCanBeRedeemedOnceAndSameKeyReplays(){IssueOtpResponse issued=service.issue(new IssueOtpRequest(parcel,student),"issue-1");VerifyOtpRequest req=new VerifyOtpRequest(parcel,staff,issued.otp(),"verify-1");VerifyOtpResponse first=service.verify(req);VerifyOtpResponse retry=service.verify(req);assertTrue(first.verified());assertEquals(first,retry);assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM verification_operations",Integer.class));}
    @Test void replacementInvalidatesPreviousOtpAndCooldownApplies(){IssueOtpResponse first=service.issue(new IssueOtpRequest(parcel,student),"issue-1");assertThrows(com.parcelpath.pickup.exception.PickupException.class,()->service.issue(new IssueOtpRequest(parcel,student),"too-soon"));jdbc.update("UPDATE pickup_otps SET created_at=? WHERE parcel_id=?",java.sql.Timestamp.from(Instant.now().minusSeconds(31)),parcel);IssueOtpResponse second=service.issue(new IssueOtpRequest(parcel,student),"issue-2");assertNotEquals(first.otp(),second.otp());assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM pickup_otps WHERE status='ACTIVE'",Integer.class));assertEquals(1,jdbc.queryForObject("SELECT count(*) FROM pickup_otps WHERE status='REPLACED'",Integer.class));}
    @Test void concurrentVerificationAllowsOneCodeRedemption(){IssueOtpResponse issued=service.issue(new IssueOtpRequest(parcel,student),"issue-1");var pool=Executors.newFixedThreadPool(8);CountDownLatch start=new CountDownLatch(1);try{List<Future<VerifyOtpResponse>> futures=new ArrayList<>();for(int i=0;i<8;i++){String key="parallel-"+i;futures.add(pool.submit(()->{start.await();return service.verify(new VerifyOtpRequest(parcel,staff,issued.otp(),key));}));}start.countDown();long successes=0;for(var f:futures)if(f.get(20,TimeUnit.SECONDS).verified())successes++;assertEquals(1,successes);}catch(Exception e){throw new AssertionError(e);}finally{pool.shutdownNow();}}
}

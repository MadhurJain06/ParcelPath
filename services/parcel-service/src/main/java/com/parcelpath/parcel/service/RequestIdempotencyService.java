package com.parcelpath.parcel.service;

import com.parcelpath.parcel.exception.IdempotencyConflictException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.SecretKey;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.sql.Timestamp;
import java.util.HexFormat;
import java.util.UUID;
import java.util.function.Supplier;

@Service
public class RequestIdempotencyService {

    private static final int KEY_MAX_LENGTH = 128;
    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;
    private final SecretKey fingerprintKey;

    public RequestIdempotencyService(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper,
                                     @Qualifier("parcelIdempotencyKey") SecretKey fingerprintKey) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
        this.fingerprintKey = fingerprintKey;
    }

    @Transactional
    public <T> StoredResponse<T> execute(String scope, UUID actorId, String idempotencyKey,
                                         Object canonicalRequest, Class<T> responseType,
                                         int responseStatus, Supplier<T> action) {
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > KEY_MAX_LENGTH) {
            throw new IllegalArgumentException("Idempotency-Key is required and must be at most 128 characters.");
        }

        Instant now = Instant.now();
        jdbcTemplate.update("DELETE FROM request_idempotency WHERE expires_at <= ?", Timestamp.from(now));
        String fingerprint = fingerprint(canonicalRequest);
        UUID recordId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO request_idempotency
                    (id, operation_scope, actor_id, idempotency_key, request_fingerprint,
                     response_status, response_body, created_at, expires_at)
                VALUES (?, ?, ?, ?, ?, NULL, NULL, ?, ?)
                ON CONFLICT (operation_scope, actor_id, idempotency_key) DO NOTHING
                """, recordId, scope, actorId, idempotencyKey, fingerprint, Timestamp.from(now),
                Timestamp.from(now.plus(24, ChronoUnit.HOURS)));

        Claim claim = jdbcTemplate.queryForObject("""
                SELECT id, request_fingerprint, response_status, response_body::text
                FROM request_idempotency
                WHERE operation_scope = ? AND actor_id = ? AND idempotency_key = ?
                FOR UPDATE
                """, (rs, row) -> new Claim(rs.getObject("id", UUID.class),
                rs.getString("request_fingerprint"), (Integer) rs.getObject("response_status"),
                rs.getString("response_body")), scope, actorId, idempotencyKey);
        if (!fingerprint.equals(claim.fingerprint())) {
            throw new IdempotencyConflictException();
        }
        if (claim.responseStatus() != null) {
            try {
                return new StoredResponse<>(claim.responseStatus(),
                        objectMapper.readValue(claim.responseBody(), responseType));
            } catch (JacksonException ex) {
                throw new IllegalStateException("Stored idempotent response could not be read.", ex);
            }
        }

        T response = action.get();
        try {
            String body = objectMapper.writeValueAsString(response);
            jdbcTemplate.update("""
                    UPDATE request_idempotency
                    SET response_status = ?, response_body = CAST(? AS jsonb)
                    WHERE id = ?
                    """, responseStatus, body, claim.id());
        } catch (JacksonException ex) {
            throw new IllegalStateException("Response could not be stored for idempotent retry.", ex);
        }
        return new StoredResponse<>(responseStatus, response);
    }

    private String fingerprint(Object canonicalRequest) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(fingerprintKey);
            return HexFormat.of().formatHex(mac.doFinal(objectMapper.writeValueAsBytes(canonicalRequest)));
        } catch (java.security.GeneralSecurityException | JacksonException ex) {
            throw new IllegalStateException("Could not fingerprint the canonical request.", ex);
        }
    }

    private record Claim(UUID id, String fingerprint, Integer responseStatus, String responseBody) {
    }

    public record StoredResponse<T>(int status, T body) {
    }
}

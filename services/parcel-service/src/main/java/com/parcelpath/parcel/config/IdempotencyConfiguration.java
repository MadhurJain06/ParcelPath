package com.parcelpath.parcel.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.util.Base64;

@Configuration
public class IdempotencyConfiguration {

    @Bean
    SecretKey parcelIdempotencyKey(@Value("${parcelpath.idempotency.hmac-secret-base64}") String secretBase64) {
        final byte[] secret;
        try {
            secret = Base64.getDecoder().decode(secretBase64);
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("PARCEL_IDEMPOTENCY_HMAC_SECRET_BASE64 must be valid Base64", ex);
        }
        if (secret.length < 32) {
            throw new IllegalStateException("PARCEL_IDEMPOTENCY_HMAC_SECRET_BASE64 must decode to at least 32 bytes");
        }
        return new SecretKeySpec(secret, "HmacSHA256");
    }
}

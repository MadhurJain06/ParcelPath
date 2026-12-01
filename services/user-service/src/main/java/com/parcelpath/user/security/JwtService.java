package com.parcelpath.user.security;

import com.parcelpath.user.dto.AuthenticatedUser;
import com.parcelpath.user.entity.Role;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
public class JwtService {

    private final JwtEncoder jwtEncoder;
    private final String issuer;
    private final String audience;
    private final Duration ttl;
    private final Clock clock;

    @Autowired
    public JwtService(JwtEncoder jwtEncoder,
                      @Value("${parcelpath.security.jwt.issuer}") String issuer,
                      @Value("${parcelpath.security.jwt.audience}") String audience,
                      @Value("${parcelpath.security.jwt.ttl}") Duration ttl) {
        this(jwtEncoder, issuer, audience, ttl, Clock.systemUTC());
    }

    JwtService(JwtEncoder jwtEncoder, String issuer, String audience, Duration ttl, Clock clock) {
        this.jwtEncoder = jwtEncoder;
        this.issuer = issuer;
        this.audience = audience;
        this.ttl = ttl;
        this.clock = clock;
    }

    public IssuedToken issue(String userId, Role role) {
        Instant issuedAt = clock.instant();
        Instant expiresAt = issuedAt.plus(ttl);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(userId)
                .audience(List.of(audience))
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .claim("role", role.name())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new IssuedToken(token, ttl.toSeconds());
    }

    public record IssuedToken(String value, long expiresInSeconds) {
    }
}

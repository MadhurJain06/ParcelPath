package com.parcelpath.notification.config;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import com.parcelpath.notification.controller.ApiExceptionHandler;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.web.SecurityFilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.http.MediaType;
import tools.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.UUID;
import java.io.IOException;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.util.Base64;
import java.util.List;

@Configuration
public class SecurityConfiguration {
    @Bean SecretKey jwtSecretKey(@Value("${parcelpath.security.jwt.secret-base64}") String value){
        byte[] secret; try{secret=Base64.getDecoder().decode(value);}catch(IllegalArgumentException e){throw new IllegalStateException("JWT_SECRET_BASE64 must be valid Base64",e);}
        if(secret.length<32)throw new IllegalStateException("JWT_SECRET_BASE64 must decode to at least 32 bytes");
        return new SecretKeySpec(secret,"HmacSHA256");
    }
    @Bean JwtDecoder jwtDecoder(SecretKey key,@Value("${parcelpath.security.jwt.issuer}") String issuer,@Value("${parcelpath.security.jwt.audience}") String audience){
        var decoder= NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        OAuth2TokenValidator<Jwt> audienceValidator=jwt->jwt.getAudience().contains(audience)?OAuth2TokenValidatorResult.success():OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token","Invalid audience",null));
        OAuth2TokenValidator<Jwt> roleValidator=jwt->List.of("ADMIN","RECEPTIONIST","STUDENT").contains(jwt.getClaimAsString("role"))
                ?OAuth2TokenValidatorResult.success():OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token","Invalid role",null));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer(issuer),audienceValidator,roleValidator)); return decoder;
    }
    @Bean SecurityFilterChain securityFilterChain(HttpSecurity http,JwtDecoder decoder,ObjectMapper mapper) throws Exception {
        var converter=new org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter();
        converter.setPrincipalClaimName("sub"); converter.setJwtGrantedAuthoritiesConverter(jwt->List.of(new SimpleGrantedAuthority("ROLE_"+jwt.getClaimAsString("role"))));
        http.csrf(c->c.disable()).sessionManagement(s->s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
          .authorizeHttpRequests(a->a.requestMatchers("/actuator/health").permitAll()
             .requestMatchers("/internal/v1/events/parcel-ready").permitAll()
             .requestMatchers(HttpMethod.GET,"/api/v1/notifications/**").hasRole("STUDENT")
             .requestMatchers(HttpMethod.PATCH,"/api/v1/notifications/*/read").hasRole("STUDENT").anyRequest().denyAll())
          .oauth2ResourceServer(o->o.jwt(j->j.decoder(decoder).jwtAuthenticationConverter(converter)))
          .exceptionHandling(e->e.authenticationEntryPoint((req,res,ex)->writeError(mapper,req,res,401,"UNAUTHORIZED","Authentication is required or invalid."))
              .accessDeniedHandler((req,res,ex)->writeError(mapper,req,res,403,"FORBIDDEN","Access is not permitted.")));
        return http.build();
    }
    private static void writeError(ObjectMapper mapper,HttpServletRequest request,HttpServletResponse response,int status,String code,String message) throws IOException {
        String trace=MDC.get("traceId");if(trace==null||trace.isBlank())trace=UUID.randomUUID().toString();
        response.setStatus(status);response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        mapper.writeValue(response.getOutputStream(),new ApiExceptionHandler.ErrorResponse(Instant.now(),status,code,message,trace));
    }
}

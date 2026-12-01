package com.parcelpath.pickup.config;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import java.time.Clock;
import java.security.SecureRandom;
@Configuration
public class PickupConfiguration {
    @Bean Clock clock(){return Clock.systemUTC();}
    @Bean SecureRandom secureRandom(){return new SecureRandom();}
}

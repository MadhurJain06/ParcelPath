package com.parcelpath.parcel.config;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import java.net.http.HttpClient;
import java.time.Duration;
@Configuration
public class PickupClientConfiguration {
    @Bean RestClient pickupRestClient(RestClient.Builder builder, @Value("${parcelpath.pickup-service.url}") String url){
        var factory=new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(5));
        return builder.clone().baseUrl(url).requestFactory(factory).build();
    }
}

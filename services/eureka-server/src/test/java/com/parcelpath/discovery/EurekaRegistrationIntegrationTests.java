package com.parcelpath.discovery;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "eureka.client.register-with-eureka=false",
        "eureka.client.fetch-registry=false"
})
class EurekaRegistrationIntegrationTests {
    @LocalServerPort int port;
    @Test
    void acceptsRegistrationAndExposesRegisteredInstanceForDiscovery() {
        RestTemplate rest = new RestTemplate();
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        String body = """
                {"instance":{"instanceId":"discovery-test-client:8089","hostName":"localhost","app":"DISCOVERY-TEST-CLIENT","ipAddr":"127.0.0.1","status":"UP","port":{"$":8089,"@enabled":"true"},"securePort":{"$":443,"@enabled":"false"},"vipAddress":"discovery-test-client","secureVipAddress":"discovery-test-client","dataCenterInfo":{"@class":"com.netflix.appinfo.InstanceInfo$DefaultDataCenterInfo","name":"MyOwn"}}}
                """;
        var registration = rest.exchange("http://localhost:%d/eureka/apps/DISCOVERY-TEST-CLIENT".formatted(port),
                HttpMethod.POST, new HttpEntity<>(body, headers), String.class);
        assertEquals(204, registration.getStatusCode().value());

        String discovered = rest.getForObject("http://localhost:%d/eureka/apps/DISCOVERY-TEST-CLIENT".formatted(port), String.class);
        assertTrue(discovered != null && discovered.contains("discovery-test-client:8089"));
    }
}

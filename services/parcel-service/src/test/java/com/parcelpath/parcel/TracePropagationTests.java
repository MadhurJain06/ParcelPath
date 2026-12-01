package com.parcelpath.parcel;

import com.sun.net.httpserver.HttpServer;
import io.micrometer.tracing.Tracer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestClient;

import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(classes = TracePropagationTests.TestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {"spring.application.name=parcel-trace-test", "management.tracing.sampling.probability=1.0",
                "management.tracing.export.zipkin.enabled=false",
                "eureka.client.enabled=false", "spring.cloud.discovery.enabled=false",
                "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration,org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration"})
class TracePropagationTests {
    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {
        @Bean RestClient traceClient(RestClient.Builder builder) { return builder.build(); }
    }

    private static final AtomicReference<String> RECEIVED_TRACEPARENT = new AtomicReference<>();
    private static final AtomicReference<String> RECEIVED_AUTHORIZATION = new AtomicReference<>();
    private static final AtomicReference<String> RECEIVED_SERVICE_TOKEN = new AtomicReference<>();
    private static HttpServer server;
    @Autowired RestClient traceClient;
    @Autowired Tracer tracer;

    @BeforeAll
    static void startDownstream() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/internal/v1/otp/issue", exchange -> {
            RECEIVED_TRACEPARENT.set(exchange.getRequestHeaders().getFirst("traceparent"));
            RECEIVED_AUTHORIZATION.set(exchange.getRequestHeaders().getFirst("Authorization"));
            RECEIVED_SERVICE_TOKEN.set(exchange.getRequestHeaders().getFirst("X-ParcelPath-Service-Token"));
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        server.start();
    }

    @AfterAll
    static void stopDownstream() {
        if (server != null) server.stop(0);
    }

    @Test
    void configuredRestClientPropagatesParentTraceAndCreatesClientSpan() {
        var parent = tracer.nextSpan().name("parcel-to-pickup-test").start();
        try (var scope = tracer.withSpan(parent)) {
            traceClient.get().uri("http://127.0.0.1:%d/internal/v1/otp/issue".formatted(server.getAddress().getPort()))
                    .header("Authorization", "Bearer test-token")
                    .header("X-ParcelPath-Service-Token", "test-service-token")
                    .retrieve().toBodilessEntity();
        } finally {
            parent.end();
        }

        String traceparent = RECEIVED_TRACEPARENT.get();
        assertNotNull(traceparent);
        String[] fields = traceparent.split("-");
        assertEquals(4, fields.length);
        assertEquals(parent.context().traceId(), fields[1]);
        assertNotEquals(parent.context().spanId(), fields[2]);
        assertTrue(traceparent.endsWith("-01"));
        assertEquals("Bearer test-token", RECEIVED_AUTHORIZATION.get());
        assertEquals("test-service-token", RECEIVED_SERVICE_TOKEN.get());
    }
}

package com.parcelpath.parcel;

import com.sun.net.httpserver.HttpServer;
import io.micrometer.tracing.Tracer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;
import org.springframework.beans.factory.annotation.Qualifier;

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
@Import({com.parcelpath.parcel.config.PickupClientConfiguration.class,
        com.parcelpath.parcel.config.NotificationClientConfiguration.class})
class TracePropagationTests {
    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {}

    private static final AtomicReference<String> RECEIVED_TRACEPARENT = new AtomicReference<>();
    private static final AtomicReference<String> RECEIVED_AUTHORIZATION = new AtomicReference<>();
    private static final AtomicReference<String> RECEIVED_SERVICE_TOKEN = new AtomicReference<>();
    private static HttpServer server;
    @Autowired @Qualifier("pickupRestClient") RestClient pickupRestClient;
    @Autowired @Qualifier("notificationRestClient") RestClient notificationRestClient;
    @Autowired Tracer tracer;

    @DynamicPropertySource
    static void configureClients(DynamicPropertyRegistry registry) {
        try {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/internal/v1/otp/issue", exchange -> {
            captureHeaders(exchange);
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        server.createContext("/internal/v1/events/parcel-ready", exchange -> {
            captureHeaders(exchange);
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        server.start();
        } catch (Exception exception) {
            throw new IllegalStateException("Could not start trace propagation test server.", exception);
        }
        String baseUrl = "http://127.0.0.1:%d".formatted(server.getAddress().getPort());
        registry.add("parcelpath.pickup-service.url", () -> baseUrl);
        registry.add("parcelpath.notification-service.url", () -> baseUrl);
    }

    @AfterAll
    static void stopDownstream() {
        if (server != null) server.stop(0);
    }

    @Test
    void configuredPickupAndNotificationClientsPropagateParentTraceAndCreateChildSpans() {
        assertPropagated(pickupRestClient, "/internal/v1/otp/issue", "parcel-to-pickup-test");
        assertPropagated(notificationRestClient, "/internal/v1/events/parcel-ready", "parcel-to-notification-test");
    }

    private void assertPropagated(RestClient client, String path, String spanName) {
        RECEIVED_TRACEPARENT.set(null);
        var parent = tracer.nextSpan().name(spanName).start();
        try (var scope = tracer.withSpan(parent)) {
            client.get().uri(path)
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

    private static void captureHeaders(com.sun.net.httpserver.HttpExchange exchange) {
        RECEIVED_TRACEPARENT.set(exchange.getRequestHeaders().getFirst("traceparent"));
        RECEIVED_AUTHORIZATION.set(exchange.getRequestHeaders().getFirst("Authorization"));
        RECEIVED_SERVICE_TOKEN.set(exchange.getRequestHeaders().getFirst("X-ParcelPath-Service-Token"));
    }
}

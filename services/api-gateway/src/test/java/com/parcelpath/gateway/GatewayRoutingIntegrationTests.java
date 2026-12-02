package com.parcelpath.gateway;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "eureka.client.enabled=false",
        "API_GATEWAY_SERVICE_NAME=api-gateway",
        "TRACING_SAMPLING_PROBABILITY=1.0",
        "spring.cloud.gateway.server.webflux.discovery.locator.enabled=false",
        "spring.cloud.gateway.server.webflux.httpclient.connect-timeout=500",
        "spring.cloud.gateway.server.webflux.httpclient.response-timeout=10s"
})
@Import(GatewayRoutingIntegrationTests.UnavailableRouteConfiguration.class)
class GatewayRoutingIntegrationTests {
    private static final Map<String, EchoService> SERVICES = startServices();
    private static final HttpClient CLIENT = HttpClient.newHttpClient();

    @LocalServerPort int port;
    @org.springframework.beans.factory.annotation.Autowired DiscoveryClient discoveryClient;
    @org.springframework.beans.factory.annotation.Autowired Environment environment;

    @TestConfiguration(proxyBeanMethods = false)
    static class UnavailableRouteConfiguration {
        @Bean RouteLocator unavailableRoute(RouteLocatorBuilder builder) {
            return builder.routes().route("test-unavailable-service", route -> route
                    .path("/__test/downstream/**").uri("lb://missing-service")).build();
        }
    }

    @DynamicPropertySource
    static void discoveryInstances(DynamicPropertyRegistry registry) {
        registry.add("spring.cloud.discovery.client.simple.instances.user-service[0].uri", () -> SERVICES.get("user-service").baseUrl());
        registry.add("spring.cloud.discovery.client.simple.instances.parcel-service[0].uri", () -> SERVICES.get("parcel-service").baseUrl());
        registry.add("spring.cloud.discovery.client.simple.instances.pickup-service[0].uri", () -> SERVICES.get("pickup-service").baseUrl());
        registry.add("spring.cloud.discovery.client.simple.instances.notification-service[0].uri", () -> SERVICES.get("notification-service").baseUrl());
    }

    @AfterAll static void stopTestServices() { SERVICES.values().forEach(EchoService::close); }

    @Test
    void onlyApprovedPublicServicesAreDiscoverableAndRouted() throws Exception {
        assertEquals("api-gateway", environment.getProperty("spring.application.name"));
        assertEquals(1.0, environment.getProperty("management.tracing.sampling.probability", Double.class));
        assertEquals("W3C", environment.getProperty("management.tracing.propagation.type"));
        assertTrue(environment.getProperty("management.tracing.export.zipkin.endpoint").endsWith("/api/v2/spans"));
        assertEquals(Set.of("user-service", "parcel-service", "pickup-service", "notification-service"),
                Set.copyOf(discoveryClient.getServices()));
        assertRouted("/api/v1/auth/login", "user-service");
        assertRouted("/api/v1/users/42", "user-service");
        assertRouted("/api/v1/parcels/42", "parcel-service");
        assertRouted("/api/v1/notifications/42", "notification-service");
        assertEquals(404, send("GET", "/internal/v1/otp/issue", null, Map.of()).statusCode());
        assertEquals(404, send("POST", "/internal/v1/events/parcel-ready", "{}", Map.of()).statusCode());
        assertEquals(404, send("GET", "/pickup/internal/v1/otp/issue", null, Map.of()).statusCode());
    }

    @Test
    void forwardsMethodBodyAuthorizationAndIdempotencyKeyAndPreservesResponse() throws Exception {
        String body = "{\"studentId\":\"c763d143-c7f3-4162-a45d-1c2a820e104f\"}";
        var response = send("POST", "/api/v1/parcels", body,
                Map.of("Authorization", "Bearer gateway-forwarding-test", "Idempotency-Key", "gateway-key-1", "Content-Type", "application/json"));
        assertEquals(201, response.statusCode());
        assertEquals("{\"service\":\"parcel-service\"}", response.body());
        CapturedRequest captured = SERVICES.get("parcel-service").lastRequest.get();
        assertEquals("POST", captured.method());
        assertEquals("/api/v1/parcels", captured.path());
        assertEquals(body, captured.body());
        assertEquals("Bearer gateway-forwarding-test", captured.authorization());
        assertEquals("gateway-key-1", captured.idempotencyKey());
    }

    @Test
    void allowsFrontendCorsPreflightForLogin() throws Exception {
        var response = send("OPTIONS", "/api/v1/auth/login", null, Map.of(
                "Origin", "http://localhost:5173",
                "Access-Control-Request-Method", "POST",
                "Access-Control-Request-Headers", "authorization,content-type,idempotency-key"));

        assertTrue(response.statusCode() >= 200 && response.statusCode() < 300);
        assertEquals("http://localhost:5173", response.headers().firstValue("Access-Control-Allow-Origin").orElse(null));
        assertNotEquals("*", response.headers().firstValue("Access-Control-Allow-Origin").orElse(null));
        assertEquals(Set.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"),
                csvHeader(response, "Access-Control-Allow-Methods"));
        assertEquals(Set.of("authorization", "content-type", "idempotency-key"),
                csvHeader(response, "Access-Control-Allow-Headers").stream().map(String::toLowerCase).collect(java.util.stream.Collectors.toSet()));
        assertEquals(1, response.headers().allValues("Access-Control-Allow-Origin").size());

        var otherOrigin = send("OPTIONS", "/api/v1/auth/login", null, Map.of(
                "Origin", "http://localhost:5174",
                "Access-Control-Request-Method", "POST"));
        assertTrue(otherOrigin.statusCode() >= 400);
        assertTrue(otherOrigin.headers().firstValue("Access-Control-Allow-Origin").isEmpty());
    }

    @Test
    void acceptsCorsLoginPostAndReturnsOriginHeader() throws Exception {
        var response = send("POST", "/api/v1/auth/login", "{\"universityId\":\"s123456\",\"password\":\"browser-test\"}", Map.of(
                "Origin", "http://localhost:5173",
                "Content-Type", "application/json"));

        assertEquals(202, response.statusCode());
        assertEquals("http://localhost:5173", response.headers().firstValue("Access-Control-Allow-Origin").orElse(null));
        assertEquals(1, response.headers().allValues("Access-Control-Allow-Origin").size());
        assertEquals("{\"service\":\"user-service\"}", response.body());
        assertEquals("POST", SERVICES.get("user-service").lastRequest.get().method());
    }

    @Test
    void forwardsTraceContextWithSameTraceAndAChildSpan() throws Exception {
        String incomingTraceId = "4bf92f3577b34da6a3ce929d0e0e4736";
        var response = send("GET", "/api/v1/parcels/trace-check", null,
                Map.of("traceparent", "00-" + incomingTraceId + "-00f067aa0ba902b7-01"));

        assertEquals(202, response.statusCode());
        String outgoing = SERVICES.get("parcel-service").lastRequest.get().traceparent();
        assertNotNull(outgoing);
        assertTrue(outgoing.startsWith("00-" + incomingTraceId + "-"), outgoing);
        assertNotEquals("00f067aa0ba902b7", outgoing.split("-")[2]);
    }

    @Test
    void returnsServiceUnavailableWhenDiscoveryHasNoInstance() throws Exception {
        var response = send("GET", "/__test/downstream/health", null, Map.of());
        assertEquals(503, response.statusCode());
    }

    private void assertRouted(String path, String service) throws Exception {
        var response = send("GET", path, null, Map.of());
        assertEquals(202, response.statusCode());
        assertEquals("{\"service\":\"%s\"}".formatted(service), response.body());
    }

    private HttpResponse<String> send(String method, String path, String body, Map<String, String> headers) throws Exception {
        var builder = HttpRequest.newBuilder(URI.create("http://localhost:%d%s".formatted(port, path)));
        headers.forEach(builder::header);
        builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        return CLIENT.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static Set<String> csvHeader(HttpResponse<?> response, String name) {
        return Set.of(response.headers().firstValue(name).orElseThrow().split("\\s*,\\s*"));
    }

    private static Map<String, EchoService> startServices() {
        var services = new LinkedHashMap<String, EchoService>();
        for (String name : Set.of("user-service", "parcel-service", "pickup-service", "notification-service")) {
            services.put(name, new EchoService(name));
        }
        return Map.copyOf(services);
    }

    private record CapturedRequest(String method, String path, String body, String authorization, String idempotencyKey,
                                   String traceparent) {}

    private static class EchoService {
        final String name;
        final HttpServer server;
        final AtomicReference<CapturedRequest> lastRequest = new AtomicReference<>();
        EchoService(String name) {
            this.name = name;
            try {
                server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
                server.createContext("/", exchange -> {
                    String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                    lastRequest.set(new CapturedRequest(exchange.getRequestMethod(), exchange.getRequestURI().toString(), body,
                            exchange.getRequestHeaders().getFirst("Authorization"), exchange.getRequestHeaders().getFirst("Idempotency-Key"),
                            exchange.getRequestHeaders().getFirst("traceparent")));
                    byte[] response = "{\"service\":\"%s\"}".formatted(name).getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().set("Content-Type", "application/json");
                    exchange.sendResponseHeaders(name.equals("parcel-service") && exchange.getRequestMethod().equals("POST") ? 201 : 202, response.length);
                    exchange.getResponseBody().write(response);
                    exchange.close();
                });
                server.start();
            } catch (Exception exception) { throw new IllegalStateException("Could not start test backend.", exception); }
        }
        String baseUrl() { return "http://127.0.0.1:%d".formatted(server.getAddress().getPort()); }
        void close() { server.stop(0); }
    }
}

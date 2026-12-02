package com.parcelpath.notification;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TracingConfigurationTests {
    @Test
    void configuresEnvironmentBackedZipkinTracingAndStructuredLogs() throws IOException {
        Properties properties = new Properties();
        try (var input = getClass().getResourceAsStream("/application.properties")) {
            properties.load(input);
        }
        assertEquals("${NOTIFICATION_SERVICE_NAME:notification-service}", properties.getProperty("spring.application.name"));
        assertEquals("${TRACING_SAMPLING_PROBABILITY:1.0}", properties.getProperty("management.tracing.sampling.probability"));
        assertEquals("W3C", properties.getProperty("management.tracing.propagation.type"));
        assertEquals("${ZIPKIN_ENDPOINT:http://localhost:9411/api/v2/spans}", properties.getProperty("management.tracing.export.zipkin.endpoint"));
        assertEquals("${STRUCTURED_LOG_FORMAT:logstash}", properties.getProperty("logging.structured.format.console"));
    }
}

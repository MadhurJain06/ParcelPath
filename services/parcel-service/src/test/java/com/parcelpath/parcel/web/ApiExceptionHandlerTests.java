package com.parcelpath.parcel.web;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.parcelpath.parcel.dto.ApiError;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApiExceptionHandlerTests {

    private final Logger logger = (Logger) LoggerFactory.getLogger(ApiExceptionHandler.class);
    private final Level previousLevel = logger.getLevel();
    private ListAppender<ILoggingEvent> appender;

    private ApiExceptionHandler handler() {
        return new ApiExceptionHandler(new ErrorResponseWriter(new ObjectMapper()));
    }

    private ListAppender<ILoggingEvent> captureLogs() {
        logger.setLevel(Level.ERROR);
        appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        return appender;
    }

    private HttpServletRequest request() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/parcels");
        request.addHeader("Authorization", "Bearer auth-header-must-not-be-logged");
        request.setContent("request-body-must-not-be-logged".getBytes(StandardCharsets.UTF_8));
        return request;
    }

    @AfterEach
    void cleanUp() {
        MDC.clear();
        if (appender != null) logger.detachAppender(appender);
        logger.setLevel(previousLevel);
    }

    @Test
    void logsUnexpectedStackWithExistingMdcTraceAndKeepsGenericResponse() {
        String traceId = "trace-from-mdc";
        MDC.put("traceId", traceId);
        captureLogs();

        var response = handler().unexpected(new IllegalStateException("diagnostic failure"), request());

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        ApiError body = response.getBody();
        assertNotNull(body);
        assertEquals(500, body.status());
        assertEquals("INTERNAL_ERROR", body.code());
        assertEquals("The request could not be completed.", body.message());
        assertEquals(traceId, body.traceId());

        ILoggingEvent event = appender.list.getFirst();
        assertTrue(event.getFormattedMessage().contains("method=POST"));
        assertTrue(event.getFormattedMessage().contains("path=/api/v1/parcels"));
        assertTrue(event.getFormattedMessage().contains("traceId=" + body.traceId()));
        assertNotNull(event.getThrowableProxy());
        assertEquals(IllegalStateException.class.getName(), event.getThrowableProxy().getClassName());
        assertTrue(event.getThrowableProxy().getStackTraceElementProxyArray().length > 0);
        assertFalse(event.getFormattedMessage().contains("auth-header-must-not-be-logged"));
        assertFalse(event.getFormattedMessage().contains("request-body-must-not-be-logged"));
    }

    @Test
    void generatesTraceOnceAndUsesItInResponseAndLogWhenMdcIsMissing() {
        captureLogs();

        var response = handler().unexpected(new IllegalArgumentException("diagnostic failure"), request());

        ApiError body = response.getBody();
        assertNotNull(body);
        UUID.fromString(body.traceId());
        ILoggingEvent event = appender.list.getFirst();
        assertTrue(event.getFormattedMessage().contains("traceId=" + body.traceId()));
        assertNotNull(event.getThrowableProxy());
        assertEquals(IllegalArgumentException.class.getName(), event.getThrowableProxy().getClassName());
        assertFalse(event.getFormattedMessage().contains("auth-header-must-not-be-logged"));
        assertFalse(event.getFormattedMessage().contains("request-body-must-not-be-logged"));
    }
}

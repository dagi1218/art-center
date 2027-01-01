
package com.artcenter.common.exception;

import com.artcenter.common.config.CorrelationIdFilter;
import com.artcenter.communication.domain.UserBlockedException;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler =
            new GlobalExceptionHandler();

    @AfterEach
    void clearMdc() {
        MDC.clear();
    }

    @Test
    void shouldReturnForbiddenWhenUserIsBlocked() {

        UserBlockedException exception = new UserBlockedException();

        HttpServletRequest request = mock(HttpServletRequest.class);

        when(request.getRequestURI()).thenReturn("/api/v1/conversations");

        ResponseEntity<ApiError> response =
                handler.handleUserBlocked(exception, request);

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("USER_BLOCKED", response.getBody().code());
        assertEquals(exception.getMessage(), response.getBody().message());
        assertEquals("/api/v1/conversations", response.getBody().path());
    }

    @Test
    void shouldIncludeCorrelationIdInDomainErrorResponse() {
        String correlationId = "test-request-123";
        MDC.put(CorrelationIdFilter.MDC_KEY, correlationId);

        UserBlockedException exception = new UserBlockedException();
        HttpServletRequest request = mock(HttpServletRequest.class);

        when(request.getRequestURI()).thenReturn("/api/v1/conversations");

        ResponseEntity<ApiError> response =
                handler.handleUserBlocked(exception, request);

        assertNotNull(response.getBody());
        assertEquals(correlationId, response.getBody().correlationId());
    }

    @Test
    void shouldReturnGenericMessageForUnexpectedException() {
        String correlationId = "unexpected-error-123";
        MDC.put(CorrelationIdFilter.MDC_KEY, correlationId);

        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getRequestURI()).thenReturn("/api/v1/test");

        Exception exception =
                new RuntimeException("Sensitive internal diagnostic information");

        ResponseEntity<ApiError> response =
                handler.handleUnexpected(exception, request);

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("INTERNAL_ERROR", response.getBody().code());
        assertEquals("An unexpected error occurred.", response.getBody().message());
        assertEquals(correlationId, response.getBody().correlationId());
        assertFalse(response.getBody().message().contains("Sensitive"));
    }
}

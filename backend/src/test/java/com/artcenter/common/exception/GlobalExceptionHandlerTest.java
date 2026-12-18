
package com.artcenter.common.exception;

import com.artcenter.communication.blocking.exception.UserBlockedException;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler =
            new GlobalExceptionHandler();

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
}

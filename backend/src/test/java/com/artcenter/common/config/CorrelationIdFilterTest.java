
package com.artcenter.common.config;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CorrelationIdFilterTest {

    private final CorrelationIdFilter filter = new CorrelationIdFilter();

    @AfterEach
    void cleanMdc() {
        MDC.clear();
    }

    @Test
    void shouldPreserveValidIncomingCorrelationId() throws Exception {
        String id = "request-123";
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(CorrelationIdFilter.HEADER_NAME, id);

        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        assertEquals(id, response.getHeader(CorrelationIdFilter.HEADER_NAME));
        verify(chain).doFilter(request, response);
        assertNull(MDC.get(CorrelationIdFilter.MDC_KEY));
    }

    @Test
    void shouldGenerateIdWhenHeaderIsMissing() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(request, response, chain);

        String generatedId = response.getHeader(CorrelationIdFilter.HEADER_NAME);

        assertNotNull(generatedId);
        assertDoesNotThrow(() -> UUID.fromString(generatedId));
    }

    @Test
    void shouldReplaceInvalidIncomingCorrelationId() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(CorrelationIdFilter.HEADER_NAME, "invalid id with spaces");

        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, mock(FilterChain.class));

        String generatedId = response.getHeader(CorrelationIdFilter.HEADER_NAME);

        assertNotNull(generatedId);
        assertDoesNotThrow(() -> UUID.fromString(generatedId));
    }

    @Test
    void shouldClearMdcEvenWhenRequestFails() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        FilterChain chain = (req, res) -> {
            assertNotNull(MDC.get(CorrelationIdFilter.MDC_KEY));
            throw new IllegalStateException("test failure");
        };

        assertThrows(
                IllegalStateException.class,
                () -> filter.doFilter(request, response, chain)
        );

        assertNull(MDC.get(CorrelationIdFilter.MDC_KEY));
    }
}

package com.artcenter.common.config;

import com.artcenter.identity.application.JwtTokenService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SameOriginCsrfFilterTest {

    private SameOriginCsrfFilter filter;

    @BeforeEach
    void setUp() {
        ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
        filter = new SameOriginCsrfFilter(List.of("http://localhost:3000", "https://artcenter.example"), mapper);
    }

    @Test
    void rejectsCrossOriginMutationWithSessionCookie() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/artworks");
        req.setServerName("api.artcenter.example");
        req.setServerPort(443);
        req.setScheme("https");
        req.addHeader("Origin", "https://evil.example");
        req.setCookies(new Cookie(JwtTokenService.ACCESS_COOKIE, "jwt-value"));

        MockHttpServletResponse res = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(req, res, chain);

        assertEquals(403, res.getStatus());
        assertTrue(res.getContentAsString().contains("CSRF_ORIGIN_REJECTED"));
    }

    @Test
    void allowsConfiguredOriginMutationWithSessionCookie() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/v1/artworks");
        req.addHeader("Origin", "http://localhost:3000");
        req.setCookies(new Cookie(JwtTokenService.ACCESS_COOKIE, "jwt-value"));

        MockHttpServletResponse res = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(req, res, chain);

        assertEquals(200, res.getStatus());
    }

    @Test
    void allowsSafeGetFromAnyOrigin() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/exhibitions");
        req.addHeader("Origin", "https://evil.example");
        req.setCookies(new Cookie(JwtTokenService.ACCESS_COOKIE, "jwt-value"));

        MockHttpServletResponse res = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(req, res, chain);

        assertEquals(200, res.getStatus());
    }
}

package com.artcenter.common.config;

import com.artcenter.common.exception.ApiError;
import com.artcenter.identity.application.JwtTokenService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Defense-in-depth Origin validation for cookie-authenticated state-changing requests.
 * Rejects cross-site browser mutations carrying session cookies from untrusted origins.
 */
public class SameOriginCsrfFilter extends OncePerRequestFilter {

    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS", "TRACE");

    private final Set<String> allowedOrigins;
    private final ObjectMapper objectMapper;

    public SameOriginCsrfFilter(List<String> allowedOrigins, ObjectMapper objectMapper) {
        this.allowedOrigins = allowedOrigins.stream()
                .map(SameOriginCsrfFilter::normalizeOrigin)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toUnmodifiableSet());
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String method = request.getMethod() == null ? "" : request.getMethod().toUpperCase(Locale.ROOT);
        if (SAFE_METHODS.contains(method) || !hasSessionCookie(request)) {
            filterChain.doFilter(request, response);
            return;
        }

        String originHeader = request.getHeader("Origin");
        if (originHeader == null || originHeader.isBlank()) {
            filterChain.doFilter(request, response);
            return;
        }

        String normalized = normalizeOrigin(originHeader);
        if (allowedOrigins.contains(normalized) || matchesRequestOrigin(request, normalized)) {
            filterChain.doFilter(request, response);
            return;
        }

        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getWriter(), new ApiError(
                Instant.now(),
                HttpStatus.FORBIDDEN.value(),
                "Forbidden",
                "CSRF_ORIGIN_REJECTED",
                "Cross-origin state-changing request with session cookie was rejected.",
                request.getRequestURI(),
                null,
                MDC.get(CorrelationIdFilter.MDC_KEY)
        ));
    }

    private boolean hasSessionCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return false;
        }
        for (Cookie cookie : cookies) {
            if (JwtTokenService.ACCESS_COOKIE.equals(cookie.getName())
                    || JwtTokenService.REFRESH_COOKIE.equals(cookie.getName())) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesRequestOrigin(HttpServletRequest request, String normalizedOrigin) {
        String scheme = request.getScheme() == null ? "" : request.getScheme().toLowerCase(Locale.ROOT);
        String host = request.getServerName() == null ? "" : request.getServerName().toLowerCase(Locale.ROOT);
        int port = request.getServerPort();
        String expected = isDefaultPort(scheme, port)
                ? scheme + "://" + host
                : scheme + "://" + host + ":" + port;
        return expected.equals(normalizedOrigin);
    }

    private static String normalizeOrigin(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        try {
            URI uri = URI.create(raw.trim());
            if (uri.getScheme() == null || uri.getHost() == null) {
                return "";
            }
            String scheme = uri.getScheme().toLowerCase(Locale.ROOT);
            String host = uri.getHost().toLowerCase(Locale.ROOT);
            int port = uri.getPort();
            return (port < 0 || isDefaultPort(scheme, port))
                    ? scheme + "://" + host
                    : scheme + "://" + host + ":" + port;
        } catch (IllegalArgumentException ex) {
            return "";
        }
    }

    private static boolean isDefaultPort(String scheme, int port) {
        return ("http".equals(scheme) && port == 80) || ("https".equals(scheme) && port == 443);
    }
}

package com.artcenter.identity.application;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Arrays;
import java.util.Optional;

/**
 * Writes the ART-119 HttpOnly SameSite=Lax session cookies.
 */
@Service
public class AuthCookieService {

    private final boolean cookieSecure;

    public AuthCookieService(
            @Value("${artcenter.security.cookie-secure:false}") boolean cookieSecure
    ) {
        this.cookieSecure = cookieSecure;
    }

    public void writeSessionCookies(HttpServletResponse response, String accessToken, String refreshToken,
                                    Duration accessLifetime, Duration refreshLifetime) {
        response.addHeader(HttpHeaders.SET_COOKIE, cookie(JwtTokenService.ACCESS_COOKIE, accessToken, accessLifetime).toString());
        response.addHeader(HttpHeaders.SET_COOKIE, cookie(JwtTokenService.REFRESH_COOKIE, refreshToken, refreshLifetime).toString());
    }

    public void clearSessionCookies(HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, cookie(JwtTokenService.ACCESS_COOKIE, "", Duration.ZERO).toString());
        response.addHeader(HttpHeaders.SET_COOKIE, cookie(JwtTokenService.REFRESH_COOKIE, "", Duration.ZERO).toString());
    }

    public Optional<String> readCookie(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return Optional.empty();
        }
        return Arrays.stream(cookies)
                .filter(cookie -> name.equals(cookie.getName()))
                .map(Cookie::getValue)
                .filter(value -> value != null && !value.isBlank())
                .findFirst();
    }

    private ResponseCookie cookie(String name, String value, Duration maxAge) {
        return ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(cookieSecure)
                .sameSite("Lax")
                .path("/")
                .maxAge(maxAge)
                .build();
    }
}

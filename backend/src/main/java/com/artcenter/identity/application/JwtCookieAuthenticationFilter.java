package com.artcenter.identity.application;

import com.artcenter.identity.domain.RefreshToken;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.RefreshTokenRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

/**
 * Authenticates requests from the HttpOnly {@code artcenter_access} cookie.
 */
public class JwtCookieAuthenticationFilter extends OncePerRequestFilter {

    private final JwtTokenService jwtTokenService;
    private final UserAccountRepository userAccountRepository;
    private final UserRoleRepository userRoleRepository;
    private final RefreshTokenRepository refreshTokenRepository;

    public JwtCookieAuthenticationFilter(
            JwtTokenService jwtTokenService,
            UserAccountRepository userAccountRepository,
            UserRoleRepository userRoleRepository,
            RefreshTokenRepository refreshTokenRepository
    ) {
        this.jwtTokenService = jwtTokenService;
        this.userAccountRepository = userAccountRepository;
        this.userRoleRepository = userRoleRepository;
        this.refreshTokenRepository = refreshTokenRepository;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        Authentication current = SecurityContextHolder.getContext().getAuthentication();
        if (current == null || current instanceof AnonymousAuthenticationToken || !current.isAuthenticated()) {
                String path = request.getRequestURI();
                boolean appealEndpoint = path.equals("/api/moderation/appeals")
                    || path.startsWith("/api/moderation/appeals/")
                    || path.equals("/api/v1/moderation/appeals")
                    || path.startsWith("/api/v1/moderation/appeals/");
            readAccessCookie(request).ifPresent(token -> authenticate(token, appealEndpoint));
        }
        filterChain.doFilter(request, response);
    }

    private void authenticate(String token, boolean appealEndpoint) {
        try {
            JwtTokenService.AuthenticatedJwt jwt = jwtTokenService.parseAccessToken(token);
            UserAccount user = userAccountRepository.findById(jwt.userId()).orElse(null);
            boolean active = user != null && "ACTIVE".equals(user.getAccountStatus());
            boolean suspendedForAppeal = appealEndpoint && user != null
                    && user.isModerationSuspended();
            if (user == null || (!active && !suspendedForAppeal)
                    || !user.isEmailVerified() || !user.isPhoneVerified()) {
                return;
            }
            RefreshToken session = refreshTokenRepository.findById(jwt.sessionId()).orElse(null);
            if (session == null || !session.isUsable() || !user.getId().equals(session.getUserId())) {
                return;
            }
            List<SimpleGrantedAuthority> authorities = userRoleRepository
                    .findAllByUserIdAndAuthorizationState(user.getId(), "ACTIVE")
                    .stream()
                    .map(UserRole::getRoleType)
                    .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                    .toList();
            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(user.getId().toString(), null, authorities);
            SecurityContextHolder.getContext().setAuthentication(authentication);
        } catch (IllegalArgumentException ignored) {
            SecurityContextHolder.clearContext();
        }
    }

    private java.util.Optional<String> readAccessCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return java.util.Optional.empty();
        }
        return Arrays.stream(cookies)
                .filter(cookie -> JwtTokenService.ACCESS_COOKIE.equals(cookie.getName()))
                .map(Cookie::getValue)
                .filter(value -> value != null && !value.isBlank())
                .findFirst();
    }
}

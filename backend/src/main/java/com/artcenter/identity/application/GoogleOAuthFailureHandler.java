package com.artcenter.identity.application;

import com.artcenter.admin.application.AuditTrailPort;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Rejects Google callback failures without establishing a session.
 */
@Component
public class GoogleOAuthFailureHandler implements AuthenticationFailureHandler {

    private final AuthCookieService authCookieService;
    private final GoogleOAuthProperties properties;
    private final AuditTrailPort auditTrailPort;

    public GoogleOAuthFailureHandler(
            AuthCookieService authCookieService,
            GoogleOAuthProperties properties,
            AuditTrailPort auditTrailPort
    ) {
        this.authCookieService = authCookieService;
        this.properties = properties;
        this.auditTrailPort = auditTrailPort;
    }

    @Override
    public void onAuthenticationFailure(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException exception
    ) throws IOException {
        SecurityContextHolder.clearContext();
        authCookieService.clearSessionCookies(response);
        auditTrailPort.recordCommitted(
                null,
                "OAUTH_LOGIN_FAILED",
                "USER",
                "unknown",
                null,
                null,
                "OAUTH_PROVIDER_FAILURE"
        );
        response.sendRedirect(properties.frontendBaseUrl() + "/login?oauth=error");
    }
}

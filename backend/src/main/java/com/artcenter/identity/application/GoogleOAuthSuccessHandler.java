package com.artcenter.identity.application;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Converts a validated Google OIDC login into ArtCenter cookies or a phone ticket.
 */
@Component
public class GoogleOAuthSuccessHandler implements AuthenticationSuccessHandler {

    private final GoogleOAuthService googleOAuthService;
    private final AuthCookieService authCookieService;
    private final JwtTokenService jwtTokenService;
    private final GoogleOAuthProperties properties;

    public GoogleOAuthSuccessHandler(
            GoogleOAuthService googleOAuthService,
            AuthCookieService authCookieService,
            JwtTokenService jwtTokenService,
            GoogleOAuthProperties properties
    ) {
        this.googleOAuthService = googleOAuthService;
        this.authCookieService = authCookieService;
        this.jwtTokenService = jwtTokenService;
        this.properties = properties;
    }

    @Override
    public void onAuthenticationSuccess(
            HttpServletRequest request,
            HttpServletResponse response,
            Authentication authentication
    ) throws IOException {
        SecurityContextHolder.clearContext();
        if (!(authentication.getPrincipal() instanceof OidcUser oidcUser)) {
            redirect(response, "/login?oauth=error");
            return;
        }
        Boolean emailVerified = oidcUser.getEmailVerified();
        GoogleOAuthResult result = googleOAuthService.complete(new GoogleProfile(
                oidcUser.getSubject(),
                oidcUser.getEmail(),
                Boolean.TRUE.equals(emailVerified),
                oidcUser.getGivenName(),
                oidcUser.getFamilyName()
        ));
        if (result.outcome() == GoogleOAuthResult.Outcome.SESSION) {
            authCookieService.writeSessionCookies(
                    response,
                    result.session().accessToken(),
                    result.session().refreshToken(),
                    jwtTokenService.accessLifetime(),
                    jwtTokenService.refreshLifetime()
            );
            redirect(response, "/?oauth=session");
            return;
        }
        authCookieService.clearSessionCookies(response);
        if (result.outcome() == GoogleOAuthResult.Outcome.PHONE_VERIFICATION_REQUIRED) {
            redirect(response, "/verify-phone?oauth=verify_phone&ticket="
                    + URLEncoder.encode(result.phoneTicket(), StandardCharsets.UTF_8));
            return;
        }
        redirect(response, "/login?oauth=error");
    }

    private void redirect(HttpServletResponse response, String path) throws IOException {
        response.sendRedirect(properties.frontendBaseUrl() + path);
    }
}

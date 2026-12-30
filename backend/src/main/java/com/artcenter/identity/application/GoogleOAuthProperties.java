package com.artcenter.identity.application;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Google OAuth client settings loaded from environment variables (ART-23).
 */
@Component
public class GoogleOAuthProperties {

    private final String clientId;
    private final String clientSecret;
    private final String frontendBaseUrl;

    public GoogleOAuthProperties(
            @Value("${GOOGLE_CLIENT_ID:}") String clientId,
            @Value("${GOOGLE_CLIENT_SECRET:}") String clientSecret,
            @Value("${artcenter.frontend.base-url:http://localhost:3000}") String frontendBaseUrl
    ) {
        this.clientId = clientId == null ? "" : clientId.trim();
        this.clientSecret = clientSecret == null ? "" : clientSecret.trim();
        this.frontendBaseUrl = frontendBaseUrl;
    }

    public boolean isConfigured() {
        return usable(clientId) && usable(clientSecret);
    }

    public String clientId() {
        return clientId;
    }

    public String clientSecret() {
        return clientSecret;
    }

    public String frontendBaseUrl() {
        return frontendBaseUrl.endsWith("/")
                ? frontendBaseUrl.substring(0, frontendBaseUrl.length() - 1)
                : frontendBaseUrl;
    }

    private static boolean usable(String value) {
        return StringUtils.hasText(value) && !value.startsWith("your-google-");
    }
}

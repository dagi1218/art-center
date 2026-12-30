package com.artcenter.common.config;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.util.StringUtils;

/**
 * Enables Google OAuth only when real client credentials are present.
 */
public class GoogleOAuthConfiguredCondition implements Condition {

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        String clientId = context.getEnvironment().getProperty("GOOGLE_CLIENT_ID", "");
        String clientSecret = context.getEnvironment().getProperty("GOOGLE_CLIENT_SECRET", "");
        return usable(clientId) && usable(clientSecret);
    }

    static boolean usable(String value) {
        return StringUtils.hasText(value) && !value.trim().startsWith("your-google-");
    }
}

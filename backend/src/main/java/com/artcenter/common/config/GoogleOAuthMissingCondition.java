package com.artcenter.common.config;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * Loads the fail-closed Google start endpoint when credentials are absent.
 */
public class GoogleOAuthMissingCondition implements Condition {

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        return !new GoogleOAuthConfiguredCondition().matches(context, metadata);
    }
}

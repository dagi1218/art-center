package com.artcenter.identity.api;

import com.artcenter.common.exception.DomainException;
import com.artcenter.common.config.GoogleOAuthMissingCondition;
import org.springframework.context.annotation.Conditional;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Fails closed when Google sign-in is requested without configured credentials.
 */
@RestController
@Conditional(GoogleOAuthMissingCondition.class)
public class GoogleOAuthUnavailableController {

    @GetMapping({"/oauth2/authorization/google", "/login/oauth2/code/google"})
    public void unavailable() {
        throw new DomainException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "GOOGLE_AUTH_NOT_CONFIGURED",
                "Google sign-in is not configured."
        );
    }
}

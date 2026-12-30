package com.artcenter.identity.application;

import java.util.UUID;

/**
 * Outcome of a validated Google sign-in. A session is present only when the
 * account is already fully verified.
 */
public record GoogleOAuthResult(
        Outcome outcome,
        UUID userId,
        AuthenticationService.LoginResult session,
        String phoneTicket,
        String failureCode
) {
    public enum Outcome {
        SESSION,
        PHONE_VERIFICATION_REQUIRED,
        REJECTED
    }

    public static GoogleOAuthResult session(UUID userId, AuthenticationService.LoginResult session) {
        return new GoogleOAuthResult(Outcome.SESSION, userId, session, null, null);
    }

    public static GoogleOAuthResult phoneRequired(UUID userId, String phoneTicket) {
        return new GoogleOAuthResult(Outcome.PHONE_VERIFICATION_REQUIRED, userId, null, phoneTicket, null);
    }

    public static GoogleOAuthResult rejected(String failureCode) {
        return new GoogleOAuthResult(Outcome.REJECTED, null, null, null, failureCode);
    }
}

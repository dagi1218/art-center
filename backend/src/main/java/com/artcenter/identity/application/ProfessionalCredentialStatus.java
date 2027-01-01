package com.artcenter.identity.application;

/** Current credential review state plus the independent authorization state. */
public record ProfessionalCredentialStatus(
        ProfessionalAccountType accountType,
        CredentialState credentialState,
        String applicationStatus,
        String authorizationState,
        boolean currentlyValid
) {
}

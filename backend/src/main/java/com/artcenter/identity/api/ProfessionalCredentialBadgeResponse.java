package com.artcenter.identity.api;

public record ProfessionalCredentialBadgeResponse(String category, String label, String credentialStatus, String scope) {
    public static final String SCOPE = "Professional credential only; this badge does not verify artwork authenticity or guarantee transaction reliability.";
}

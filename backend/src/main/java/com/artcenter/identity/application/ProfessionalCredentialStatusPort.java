package com.artcenter.identity.application;

import java.util.UUID;

/** Internal identity-module query for current professional credential and authorization state. */
public interface ProfessionalCredentialStatusPort {
    ProfessionalCredentialStatus getStatus(ProfessionalAccountType accountType, UUID accountId);
}

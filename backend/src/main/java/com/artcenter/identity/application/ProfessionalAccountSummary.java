package com.artcenter.identity.application;

import java.util.UUID;

public record ProfessionalAccountSummary(
        ProfessionalAccountType accountType,
        UUID accountId,
        String displayName
) {
}

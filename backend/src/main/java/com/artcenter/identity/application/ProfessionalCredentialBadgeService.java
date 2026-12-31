package com.artcenter.identity.application;

import com.artcenter.identity.api.ProfessionalCredentialBadgeResponse;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class ProfessionalCredentialBadgeService {
    private static final String ACTIVE = "ACTIVE";
    private final UserAccountRepository accounts;
    private final ProfessionalCredentialStatusPort credentialStatuses;

    public ProfessionalCredentialBadgeService(
            UserAccountRepository accounts,
            ProfessionalCredentialStatusPort credentialStatuses
    ) {
        this.accounts = accounts;
        this.credentialStatuses = credentialStatuses;
    }

    @Transactional(readOnly = true)
    public List<ProfessionalCredentialBadgeResponse> forUser(UUID userId) {
        var account = accounts.findById(userId).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND,
                "USER_NOT_FOUND",
                "User was not found."
        ));
        if (!ACTIVE.equalsIgnoreCase(account.getAccountStatus())
                || !account.isEmailVerified()
                || !account.isPhoneVerified()) {
            return List.of();
        }

        List<ProfessionalCredentialBadgeResponse> badges = new ArrayList<>();
        if (credentialStatuses.getStatus(ProfessionalAccountType.ARTIST, userId).currentlyValid()) {
            badges.add(badge("ARTIST", "Verified Artist", "APPROVED"));
        }
        if (credentialStatuses.getStatus(ProfessionalAccountType.CURATOR, userId).currentlyValid()) {
            badges.add(badge("CURATOR", "Authorized Curator", "APPROVED"));
        }
        return List.copyOf(badges);
    }

    private ProfessionalCredentialBadgeResponse badge(String category, String label, String status) {
        return new ProfessionalCredentialBadgeResponse(
                category, label, status, ProfessionalCredentialBadgeResponse.SCOPE);
    }
}

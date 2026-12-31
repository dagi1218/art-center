package com.artcenter.identity.application;

import com.artcenter.identity.domain.ApplicationStatus;
import com.artcenter.identity.domain.Institution;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.ArtistApplicationRepository;
import com.artcenter.identity.infrastructure.CuratorApplicationRepository;
import com.artcenter.identity.infrastructure.InstitutionRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;
import java.util.Locale;

@Service
public class ProfessionalCredentialStatusService implements ProfessionalCredentialStatusPort {
    private final UserAccountRepository accounts;
    private final UserRoleRepository roles;
    private final ArtistApplicationRepository artistApplications;
    private final CuratorApplicationRepository curatorApplications;
    private final InstitutionRepository institutions;

    public ProfessionalCredentialStatusService(
            UserAccountRepository accounts,
            UserRoleRepository roles,
            ArtistApplicationRepository artistApplications,
            CuratorApplicationRepository curatorApplications,
            InstitutionRepository institutions
    ) {
        this.accounts = accounts;
        this.roles = roles;
        this.artistApplications = artistApplications;
        this.curatorApplications = curatorApplications;
        this.institutions = institutions;
    }

    @Override
    @Transactional(readOnly = true)
    public ProfessionalCredentialStatus getStatus(ProfessionalAccountType accountType, UUID accountId) {
        if (accountType == null || accountId == null) {
            return new ProfessionalCredentialStatus(accountType, CredentialState.NOT_APPLIED, null, "MISSING", false);
        }
        return switch (accountType) {
            case ARTIST -> userCredentialStatus(accountType, accountId, "ARTIST", true);
            case CURATOR -> userCredentialStatus(accountType, accountId, "CURATOR", false);
            case INSTITUTION -> institutionCredentialStatus(accountId);
        };
    }

    private ProfessionalCredentialStatus userCredentialStatus(
            ProfessionalAccountType accountType,
            UUID userId,
            String roleType,
            boolean artist
    ) {
        UserAccount account = accounts.findById(userId).orElse(null);
        UserRole role = roles.findByUserIdAndRoleType(userId, roleType).orElse(null);
        ApplicationStatus applicationStatus = artist
                ? artistApplications.findTopByApplicantIdOrderBySubmittedAtDesc(userId)
                        .map(app -> app.getStatus()).orElse(null)
                : curatorApplications.findTopByApplicantIdOrderBySubmittedAtDesc(userId)
                        .map(app -> app.getStatus()).orElse(null);
        String authorizationState = role == null ? "MISSING" : role.getAuthorizationState().toUpperCase(Locale.ROOT);
        String applicationState = applicationStatus == null ? null : applicationStatus.name();

        if (account == null) {
            return new ProfessionalCredentialStatus(accountType, CredentialState.NOT_APPLIED,
                    applicationState, authorizationState, false);
        }
        if ("SUSPENDED".equalsIgnoreCase(account.getAccountStatus())) {
            return new ProfessionalCredentialStatus(accountType, CredentialState.SUSPENDED,
                    applicationState, authorizationState, false);
        }
        if (!"ACTIVE".equalsIgnoreCase(account.getAccountStatus())
                || !account.isEmailVerified() || !account.isPhoneVerified()) {
            return new ProfessionalCredentialStatus(accountType, CredentialState.UNVERIFIED,
                    applicationState, authorizationState, false);
        }
        if (role != null && "REVOKED".equalsIgnoreCase(role.getAuthorizationState())) {
            return new ProfessionalCredentialStatus(accountType, CredentialState.REVOKED,
                    applicationState, authorizationState, false);
        }
        if (role != null && "SUSPENDED".equalsIgnoreCase(role.getAuthorizationState())) {
            return new ProfessionalCredentialStatus(accountType, CredentialState.SUSPENDED,
                    applicationState, authorizationState, false);
        }
        if (role != null && "REJECTED".equalsIgnoreCase(role.getAuthorizationState())) {
            return new ProfessionalCredentialStatus(accountType, CredentialState.REJECTED,
                    applicationState, authorizationState, false);
        }
        if (applicationStatus == ApplicationStatus.REJECTED) {
            return new ProfessionalCredentialStatus(accountType, CredentialState.REJECTED,
                    applicationState, authorizationState, false);
        }
        if (applicationStatus == ApplicationStatus.PENDING) {
            return new ProfessionalCredentialStatus(accountType, CredentialState.PENDING,
                    applicationState, authorizationState, false);
        }
        boolean valid = applicationStatus == ApplicationStatus.APPROVED
                && role != null && role.isActive();
        return new ProfessionalCredentialStatus(accountType,
                valid ? CredentialState.APPROVED
                        : applicationStatus == null ? CredentialState.NOT_APPLIED : CredentialState.UNVERIFIED,
                applicationState,
                authorizationState,
                valid);
    }

    private ProfessionalCredentialStatus institutionCredentialStatus(UUID institutionId) {
        Institution institution = institutions.findById(institutionId).orElse(null);
        if (institution == null) {
            return new ProfessionalCredentialStatus(ProfessionalAccountType.INSTITUTION,
                    CredentialState.NOT_APPLIED, null, "MISSING", false);
        }
        CredentialState state = switch (institution.getVerificationStatus()) {
            case VERIFIED -> CredentialState.APPROVED;
            case PENDING -> CredentialState.PENDING;
            case REVOKED -> CredentialState.REVOKED;
            case UNVERIFIED -> CredentialState.UNVERIFIED;
        };
        return new ProfessionalCredentialStatus(ProfessionalAccountType.INSTITUTION,
                state, institution.getVerificationStatus().name(), institution.getVerificationStatus().name(),
                institution.isVerified());
    }

}

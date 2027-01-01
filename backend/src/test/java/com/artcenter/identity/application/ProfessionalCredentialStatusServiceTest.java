package com.artcenter.identity.application;

import com.artcenter.identity.domain.ApplicationStatus;
import com.artcenter.identity.domain.ArtistApplication;
import com.artcenter.identity.domain.Institution;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.domain.VerificationStatus;
import com.artcenter.identity.infrastructure.ArtistApplicationRepository;
import com.artcenter.identity.infrastructure.CuratorApplicationRepository;
import com.artcenter.identity.infrastructure.InstitutionRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfessionalCredentialStatusServiceTest {
    @Mock UserAccountRepository accounts;
    @Mock UserRoleRepository roles;
    @Mock ArtistApplicationRepository artistApplications;
    @Mock CuratorApplicationRepository curatorApplications;
    @Mock InstitutionRepository institutions;

    @Test
    void approvedApplicationAndActiveRoleProduceCurrentCredential() {
        UUID id = UUID.randomUUID();
        when(accounts.findById(id)).thenReturn(Optional.of(
                new UserAccount(id, "artist@example.com", null, "A", "B", true, true, "ACTIVE")));
        when(roles.findByUserIdAndRoleType(id, "ARTIST"))
                .thenReturn(Optional.of(new UserRole(UUID.randomUUID(), id, "ARTIST", "ACTIVE")));
        ArtistApplication application = mock(ArtistApplication.class);
        when(application.getStatus()).thenReturn(ApplicationStatus.APPROVED);
        when(artistApplications.findTopByApplicantIdOrderBySubmittedAtDesc(id)).thenReturn(Optional.of(application));

        var status = service().getStatus(ProfessionalAccountType.ARTIST, id);

        assertThat(status.credentialState()).isEqualTo(CredentialState.APPROVED);
        assertThat(status.currentlyValid()).isTrue();
    }

    @Test
    void reportsApplicationAndAuthorizationStateSeparately() {
        UUID id = UUID.randomUUID();
        when(accounts.findById(id)).thenReturn(Optional.of(
                new UserAccount(id, "artist@example.com", null, "A", "B", true, true, "ACTIVE")));
        when(roles.findByUserIdAndRoleType(id, "ARTIST"))
                .thenReturn(Optional.of(new UserRole(UUID.randomUUID(), id, "ARTIST", "SUSPENDED")));
        ArtistApplication application = mock(ArtistApplication.class);
        when(application.getStatus()).thenReturn(ApplicationStatus.APPROVED);
        when(artistApplications.findTopByApplicantIdOrderBySubmittedAtDesc(id)).thenReturn(Optional.of(application));

        var status = service().getStatus(ProfessionalAccountType.ARTIST, id);

        assertThat(status.credentialState()).isEqualTo(CredentialState.SUSPENDED);
        assertThat(status.applicationStatus()).isEqualTo("APPROVED");
        assertThat(status.authorizationState()).isEqualTo("SUSPENDED");
        assertThat(status.currentlyValid()).isFalse();
    }

    @Test
    void reportsPendingAndRejectedApplicationsAsNotCurrentlyValid() {
        UUID id = UUID.randomUUID();
        when(accounts.findById(id)).thenReturn(Optional.of(
                new UserAccount(id, "artist@example.com", null, "A", "B", true, true, "ACTIVE")));
        when(roles.findByUserIdAndRoleType(id, "ARTIST")).thenReturn(Optional.empty());
        ArtistApplication application = mock(ArtistApplication.class);
        when(artistApplications.findTopByApplicantIdOrderBySubmittedAtDesc(id)).thenReturn(Optional.of(application));
        when(application.getStatus()).thenReturn(ApplicationStatus.REJECTED);
        var rejected = service().getStatus(ProfessionalAccountType.ARTIST, id);
        when(application.getStatus()).thenReturn(ApplicationStatus.PENDING);
        var pending = service().getStatus(ProfessionalAccountType.ARTIST, id);

        assertThat(rejected.credentialState()).isEqualTo(CredentialState.REJECTED);
        assertThat(pending.credentialState()).isEqualTo(CredentialState.PENDING);
        assertThat(rejected.currentlyValid()).isFalse();
        assertThat(pending.currentlyValid()).isFalse();
    }

    @Test
    void institutionVerificationStateIsQueryableAndOnlyVerifiedIsCurrentlyValid() {
        UUID id = UUID.randomUUID();
        Institution institution = mock(Institution.class);
        when(institutions.findById(id)).thenReturn(Optional.of(institution));
        when(institution.getVerificationStatus()).thenReturn(VerificationStatus.REVOKED);

        var revoked = service().getStatus(ProfessionalAccountType.INSTITUTION, id);

        assertThat(revoked.credentialState()).isEqualTo(CredentialState.REVOKED);
        assertThat(revoked.authorizationState()).isEqualTo("REVOKED");
        assertThat(revoked.currentlyValid()).isFalse();
    }

    @Test
    void verifiedInstitutionIsCurrentlyValid() {
        UUID id = UUID.randomUUID();
        Institution institution = mock(Institution.class);
        when(institutions.findById(id)).thenReturn(Optional.of(institution));
        when(institution.getVerificationStatus()).thenReturn(VerificationStatus.VERIFIED);
        when(institution.isVerified()).thenReturn(true);

        var status = service().getStatus(ProfessionalAccountType.INSTITUTION, id);

        assertThat(status.credentialState()).isEqualTo(CredentialState.APPROVED);
        assertThat(status.currentlyValid()).isTrue();
    }

    private ProfessionalCredentialStatusService service() {
        return new ProfessionalCredentialStatusService(
                accounts, roles, artistApplications, curatorApplications, institutions);
    }
}

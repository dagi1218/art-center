package com.artcenter.identity.application;

import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProfessionalCredentialBadgeServiceTest {
    @Mock UserAccountRepository accounts;
    @Mock ProfessionalCredentialStatusPort statuses;

    @Test
    void displaysOnlyCurrentlyValidCredentialsAndCarriesTheBadgeScope() {
        UUID id = UUID.randomUUID();
        when(accounts.findById(id)).thenReturn(Optional.of(
                new UserAccount(id, "person@example.com", null, "A", "B", true, true, "ACTIVE")));
        when(statuses.getStatus(ProfessionalAccountType.ARTIST, id)).thenReturn(status(
                ProfessionalAccountType.ARTIST, CredentialState.APPROVED, true));
        when(statuses.getStatus(ProfessionalAccountType.CURATOR, id)).thenReturn(status(
                ProfessionalAccountType.CURATOR, CredentialState.SUSPENDED, false));

        var badges = new ProfessionalCredentialBadgeService(accounts, statuses).forUser(id);

        assertThat(badges).extracting("category").containsExactly("ARTIST");
        assertThat(badges.getFirst().scope())
                .contains("does not verify artwork authenticity")
                .contains("transaction reliability");
    }

    @Test
    void inactiveOrUnverifiedAccountsReceiveNoBadges() {
        UUID id = UUID.randomUUID();
        when(accounts.findById(id)).thenReturn(Optional.of(
                new UserAccount(id, "person@example.com", null, "A", "B", false, true, "ACTIVE")));

        assertThat(new ProfessionalCredentialBadgeService(accounts, statuses).forUser(id)).isEmpty();
    }

    private ProfessionalCredentialStatus status(
            ProfessionalAccountType type,
            CredentialState state,
            boolean valid
    ) {
        return new ProfessionalCredentialStatus(type, state, state.name(), state.name(), valid);
    }
}

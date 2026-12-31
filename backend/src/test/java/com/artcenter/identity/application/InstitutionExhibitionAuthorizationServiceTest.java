package com.artcenter.identity.application;

import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.domain.Institution;
import com.artcenter.identity.domain.InstitutionRepresentative;
import com.artcenter.identity.domain.InstitutionType;
import com.artcenter.identity.domain.RepresentativeScope;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.InstitutionRepository;
import com.artcenter.identity.infrastructure.InstitutionRepresentativeRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class InstitutionExhibitionAuthorizationServiceTest {
    private final InstitutionRepository institutions = mock(InstitutionRepository.class);
    private final InstitutionRepresentativeRepository representatives = mock(InstitutionRepresentativeRepository.class);
    private final UserRoleRepository roles = mock(UserRoleRepository.class);
    private final InstitutionExhibitionAuthorizationService service =
            new InstitutionExhibitionAuthorizationService(institutions, representatives, roles);

    @Test
    void onlyCurrentlyActiveInstitutionRolesAndEditableRepresentativeScopesCanOrganize() {
        UUID institutionId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        Institution institution = verifiedInstitution(institutionId);
        when(institutions.findById(institutionId)).thenReturn(Optional.of(institution));
        when(roles.findByUserIdAndRoleType(actorId, "INSTITUTION_REP"))
                .thenReturn(Optional.of(new UserRole(UUID.randomUUID(), actorId, "INSTITUTION_REP", "ACTIVE")));

        InstitutionRepresentative delegate = new InstitutionRepresentative(
                UUID.randomUUID(), institutionId, actorId, RepresentativeScope.CURATOR_DELEGATE, UUID.randomUUID());
        when(representatives.findByInstitutionIdAndUserIdAndStatus(institutionId, actorId, "ACTIVE"))
                .thenReturn(Optional.of(delegate));
        service.requireCanOrganizeExhibition(institutionId, actorId);
        assertThat(service.canOrganizeExhibition(institutionId, actorId)).isTrue();

        delegate.changePermission(RepresentativeScope.VIEWER, "ACTIVE");
        assertThatThrownBy(() -> service.requireCanOrganizeExhibition(institutionId, actorId))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        delegate.changePermission(RepresentativeScope.CURATOR_DELEGATE, "REVOKED");
        assertThat(service.canOrganizeExhibition(institutionId, actorId)).isFalse();
    }

    @Test
    void unverifiedInstitutionCannotUseRepresentativePermissions() {
        UUID institutionId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        Institution institution = new Institution(institutionId, "Unverified Gallery", InstitutionType.GALLERY,
                "Addis Ababa", "A gallery awaiting institutional verification.", null, actorId);
        when(institutions.findById(institutionId)).thenReturn(Optional.of(institution));

        assertThatThrownBy(() -> service.requireCanOrganizeExhibition(institutionId, actorId))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getCode()).isEqualTo("INSTITUTION_NOT_VERIFIED"));
        assertThat(service.canOrganizeExhibition(institutionId, actorId)).isFalse();
    }

    private Institution verifiedInstitution(UUID institutionId) {
        Institution institution = new Institution(institutionId, "Verified Gallery", InstitutionType.GALLERY,
                "Addis Ababa", "A verified gallery supporting regional exhibitions.", null, UUID.randomUUID());
        institution.submitVerification(List.of("https://example.com/license.pdf"), "License supplied.");
        institution.approveVerification(UUID.randomUUID(), "License verified.");
        return institution;
    }
}

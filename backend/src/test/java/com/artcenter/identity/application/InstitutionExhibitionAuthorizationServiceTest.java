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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InstitutionExhibitionAuthorizationServiceTest {

    @Mock
    private InstitutionRepository institutions;

    @Mock
    private InstitutionRepresentativeRepository representatives;

    @Mock
    private UserRoleRepository roles;

    private InstitutionExhibitionAuthorizationService authorization;

    @BeforeEach
    void setUp() {
        authorization = new InstitutionExhibitionAuthorizationService(institutions, representatives, roles);
    }

    @Test
    void activeCuratorDelegateCanOrganizeVerifiedInstitutionWithoutAdminApproval() {
        UUID institutionId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        when(institutions.findById(institutionId)).thenReturn(Optional.of(institution(institutionId, true)));
        when(roles.findByUserIdAndRoleType(actorId, "INSTITUTION_REP"))
                .thenReturn(Optional.of(role(actorId, "ACTIVE")));
        when(representatives.findByInstitutionIdAndUserIdAndStatus(institutionId, actorId, "ACTIVE"))
                .thenReturn(Optional.of(new InstitutionRepresentative(UUID.randomUUID(), institutionId, actorId,
                        RepresentativeScope.CURATOR_DELEGATE, UUID.randomUUID())));

        assertThatCode(() -> authorization.requireCanOrganizeExhibition(institutionId, actorId))
                .doesNotThrowAnyException();
        assertThat(authorization.canOrganizeExhibition(institutionId, actorId)).isTrue();
    }

    @Test
    void inactiveInstitutionRepresentativeRoleIsDenied() {
        UUID institutionId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        when(institutions.findById(institutionId)).thenReturn(Optional.of(institution(institutionId, true)));
        when(roles.findByUserIdAndRoleType(actorId, "INSTITUTION_REP"))
                .thenReturn(Optional.of(role(actorId, "REVOKED")));

        assertThatThrownBy(() -> authorization.requireCanOrganizeExhibition(institutionId, actorId))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("active manager or curator delegate");
        assertThat(authorization.canOrganizeExhibition(institutionId, actorId)).isFalse();
    }

    @Test
    void revokingRepresentativePermissionTakesEffectOnTheNextOperation() {
        UUID institutionId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        when(institutions.findById(institutionId)).thenReturn(Optional.of(institution(institutionId, true)));
        when(roles.findByUserIdAndRoleType(actorId, "INSTITUTION_REP"))
                .thenReturn(Optional.of(role(actorId, "ACTIVE")));
        InstitutionRepresentative delegate = new InstitutionRepresentative(UUID.randomUUID(), institutionId,
                actorId, RepresentativeScope.CURATOR_DELEGATE, UUID.randomUUID());
        when(representatives.findByInstitutionIdAndUserIdAndStatus(institutionId, actorId, "ACTIVE"))
                .thenReturn(Optional.of(delegate), Optional.empty());

        authorization.requireCanOrganizeExhibition(institutionId, actorId);
        assertThat(authorization.canOrganizeExhibition(institutionId, actorId)).isFalse();
        assertThatThrownBy(() -> authorization.requireCanOrganizeExhibition(institutionId, actorId))
                .isInstanceOf(DomainException.class);
    }

    @Test
    void unverifiedInstitutionCannotBeOrganizedByItsRepresentative() {
        UUID institutionId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        when(institutions.findById(institutionId)).thenReturn(Optional.of(institution(institutionId, false)));

        assertThatThrownBy(() -> authorization.requireCanOrganizeExhibition(institutionId, actorId))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("verification is required");
    }

    private Institution institution(UUID id, boolean verified) {
        Institution institution = new Institution(id, "Test Gallery", InstitutionType.GALLERY,
                "Addis Ababa", "A verified art gallery.", null, UUID.randomUUID());
        if (verified) institution.approveVerification(UUID.randomUUID(), "Verified");
        return institution;
    }

    private UserRole role(UUID actorId, String status) {
        return new UserRole(UUID.randomUUID(), actorId, "INSTITUTION_REP", status);
    }
}

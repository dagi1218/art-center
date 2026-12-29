package com.artcenter.identity.application;

import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.domain.Institution;
import com.artcenter.identity.domain.InstitutionRepresentative;
import com.artcenter.identity.infrastructure.InstitutionRepository;
import com.artcenter.identity.infrastructure.InstitutionRepresentativeRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class InstitutionExhibitionAuthorizationService implements InstitutionExhibitionAuthorization {
    private final InstitutionRepository institutions;
    private final InstitutionRepresentativeRepository representatives;
    private final UserRoleRepository roles;

    public InstitutionExhibitionAuthorizationService(
            InstitutionRepository institutions,
            InstitutionRepresentativeRepository representatives,
            UserRoleRepository roles
    ) {
        this.institutions = institutions;
        this.representatives = representatives;
        this.roles = roles;
    }

    @Override
    @Transactional(readOnly = true)
    public void requireCanOrganizeExhibition(UUID institutionId, UUID actorId) {
        Institution institution = institutions.findById(institutionId).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND, "INSTITUTION_NOT_FOUND", "Institutional profile was not found."));
        institution.ensureVerifiedForPrivilegedAction();
        boolean allowed = activeInstitutionRep(actorId) && representatives.findByInstitutionIdAndUserIdAndStatus(institutionId, actorId, "ACTIVE")
                .map(InstitutionRepresentative::canEditProfile)
                .orElse(false);
        if (!allowed) {
            throw new DomainException(HttpStatus.FORBIDDEN, "INSTITUTION_FORBIDDEN",
                    "An active manager or curator delegate permission is required for this institution.");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public boolean canOrganizeExhibition(UUID institutionId, UUID actorId) {
        return activeInstitutionRep(actorId) && institutions.findById(institutionId)
                .filter(Institution::isVerified)
                .flatMap(ignored -> representatives.findByInstitutionIdAndUserIdAndStatus(institutionId, actorId, "ACTIVE"))
                .map(InstitutionRepresentative::canEditProfile)
                .orElse(false);
    }

    private boolean activeInstitutionRep(UUID actorId) {
        return roles.findByUserIdAndRoleType(actorId, "INSTITUTION_REP")
                .map(role -> role.isActive())
                .orElse(false);
    }
}

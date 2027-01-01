package com.artcenter.identity.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.api.InstitutionProfileResponse;
import com.artcenter.identity.api.InstitutionRepresentativeRequest;
import com.artcenter.identity.api.InstitutionRepresentativeResponse;
import com.artcenter.identity.api.InstitutionRequest;
import com.artcenter.identity.domain.Institution;
import com.artcenter.identity.domain.InstitutionRepresentative;
import com.artcenter.identity.domain.InstitutionType;
import com.artcenter.identity.domain.RepresentativeScope;
import com.artcenter.identity.domain.VerificationStatus;
import com.artcenter.identity.infrastructure.InstitutionRepresentativeRepository;
import com.artcenter.identity.infrastructure.InstitutionRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Application service managing institutional profile creation, updates,
 * representative authorization checks, and verified-privilege guards (ART-67, FR-GOV-003).
 */
@Service
@Transactional
public class InstitutionService {

    private final InstitutionRepository institutionRepository;
    private final InstitutionRepresentativeRepository representativeRepository;
    private final CurrentUserPort currentUserPort;
    private final AuditTrailPort auditTrailPort;
    private final UserRoleRepository userRoleRepository;
    private final RoleAssignmentService roleAssignmentService;

    public InstitutionService(
            InstitutionRepository institutionRepository,
            InstitutionRepresentativeRepository representativeRepository,
            CurrentUserPort currentUserPort,
            AuditTrailPort auditTrailPort,
            UserRoleRepository userRoleRepository,
            RoleAssignmentService roleAssignmentService
    ) {
        this.institutionRepository = institutionRepository;
        this.representativeRepository = representativeRepository;
        this.currentUserPort = currentUserPort;
        this.auditTrailPort = auditTrailPort;
        this.userRoleRepository = userRoleRepository;
        this.roleAssignmentService = roleAssignmentService;
    }

    public InstitutionProfileResponse createInstitution(InstitutionRequest request) {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        if (!user.isContactVerified()) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "CONTACT_VERIFICATION_REQUIRED",
                    "Verify your email and phone number before creating an institutional profile."
            );
        }

        String normalizedName = request.name().trim();
        if (institutionRepository.existsByNameIgnoreCase(normalizedName)) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "INSTITUTION_ALREADY_EXISTS",
                    "An institution with that name already exists."
            );
        }

        InstitutionType type = parseInstitutionType(request.institutionType());
        String normalizedWebsite = normalizeOptionalHttpUrl(request.websiteUrl());

        Institution institution = new Institution(
                UUID.randomUUID(),
                normalizedName,
                type,
                request.location().trim(),
                request.description().trim(),
                normalizedWebsite,
                user.id()
        );
        Institution saved = institutionRepository.save(institution);

        InstitutionRepresentative creatorRep = new InstitutionRepresentative(
                UUID.randomUUID(),
                saved.getId(),
                user.id(),
                RepresentativeScope.MANAGER,
                user.id()
        );
        representativeRepository.save(creatorRep);
        ensureActiveRepresentativeRole(user.id(), user.id());

        auditTrailPort.record(
                user.id(),
                "INSTITUTION_CREATED",
                "institution",
                saved.getId().toString(),
                null,
                VerificationStatus.UNVERIFIED.name(),
                saved.getName()
        );

        return InstitutionProfileResponse.from(saved, true, false);
    }

    @Transactional(readOnly = true)
    public List<InstitutionProfileResponse> listInstitutions(String statusFilter) {
        List<Institution> institutions;
        if (statusFilter != null && !statusFilter.isBlank()) {
            VerificationStatus parsed = parseVerificationStatus(statusFilter);
            institutions = institutionRepository.findByVerificationStatusOrderByCreatedAtDesc(parsed);
        } else {
            institutions = institutionRepository.findAllByOrderByCreatedAtDesc()
                    .stream()
                    .filter(inst -> inst.getVerificationStatus() != VerificationStatus.REVOKED)
                    .toList();
        }

        Optional<AuthenticatedUserSummary> caller = currentUserPort.findCurrentUser();
        Set<UUID> editableIds = caller
                .filter(user -> user.hasRole("INSTITUTION_REP"))
                .map(user -> representativeRepository.findAllByUserIdAndStatus(user.id(), "ACTIVE")
                        .stream()
                        .filter(InstitutionRepresentative::canEditProfile)
                        .map(InstitutionRepresentative::getInstitutionId)
                        .collect(Collectors.toSet()))
                .orElse(Set.of());
        Set<UUID> representativeManagementIds = caller
                .filter(user -> user.hasRole("INSTITUTION_REP"))
                .map(user -> representativeRepository.findAllByUserIdAndStatus(user.id(), "ACTIVE")
                        .stream()
                        .filter(rep -> rep.getPermissionScope() == RepresentativeScope.MANAGER)
                        .map(InstitutionRepresentative::getInstitutionId)
                        .collect(Collectors.toSet()))
                .orElse(Set.of());
        boolean isAdmin = caller.map(user -> user.hasRole("ADMIN")).orElse(false);

        return institutions.stream()
                .map(inst -> InstitutionProfileResponse.from(
                        inst,
                        isAdmin || editableIds.contains(inst.getId()),
                        inst.isVerified() && representativeManagementIds.contains(inst.getId())
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<InstitutionSearchResult> searchPublic(String query, Pageable pageable) {
        return searchPublic(query, null, "RELEVANCE", pageable);
    }

    @Transactional(readOnly = true)
    public Page<InstitutionSearchResult> searchPublic(
            String query,
            InstitutionType institutionType,
            String sortOrder,
            Pageable pageable
    ) {
        return institutionRepository.searchPublic(query, institutionType, sortOrder, pageable)
                .map(InstitutionSearchResult::from);
    }

    @Transactional(readOnly = true)
    public List<InstitutionProfileResponse> listMyInstitutions() {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        if (!user.hasRole("INSTITUTION_REP")) {
            return List.of();
        }
        List<InstitutionRepresentative> memberships =
                representativeRepository.findAllByUserIdAndStatus(user.id(), "ACTIVE");
        if (memberships.isEmpty()) {
            return List.of();
        }
        Set<UUID> institutionIds = memberships.stream()
                .map(InstitutionRepresentative::getInstitutionId)
                .collect(Collectors.toSet());
        Set<UUID> editableIds = memberships.stream()
                .filter(InstitutionRepresentative::canEditProfile)
                .map(InstitutionRepresentative::getInstitutionId)
                .collect(Collectors.toSet());
        Set<UUID> representativeManagementIds = memberships.stream()
                .filter(rep -> rep.getPermissionScope() == RepresentativeScope.MANAGER)
                .map(InstitutionRepresentative::getInstitutionId)
                .collect(Collectors.toSet());

        return institutionRepository.findByIdInOrderByCreatedAtDesc(institutionIds)
                .stream()
                .map(inst -> InstitutionProfileResponse.from(
                        inst,
                        user.hasRole("ADMIN") || editableIds.contains(inst.getId()),
                        inst.isVerified() && representativeManagementIds.contains(inst.getId())
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public InstitutionProfileResponse getInstitution(UUID institutionId) {
        Institution institution = institutionRepository.findById(institutionId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "INSTITUTION_NOT_FOUND",
                        "Institutional profile was not found."
                ));

        Optional<AuthenticatedUserSummary> caller = currentUserPort.findCurrentUser();
        boolean canManage = caller.map(user -> canManageInstitution(user, institution.getId())).orElse(false);
        boolean canManageRepresentatives = caller
                .map(user -> institution.isVerified() && canManageInstitutionRepresentatives(user, institution.getId()))
                .orElse(false);

        return InstitutionProfileResponse.from(institution, canManage, canManageRepresentatives);
    }

    public InstitutionProfileResponse updateInstitution(UUID institutionId, InstitutionRequest request) {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        Institution institution = institutionRepository.findById(institutionId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "INSTITUTION_NOT_FOUND",
                        "Institutional profile was not found."
                ));

        if (!canManageInstitution(user, institutionId)) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "INSTITUTION_FORBIDDEN",
                    "Only an authorized representative for this institution can update its profile."
            );
        }

        String normalizedName = request.name().trim();
        if (institutionRepository.existsByNameIgnoreCaseAndIdNot(normalizedName, institutionId)) {
            throw new DomainException(
                    HttpStatus.CONFLICT,
                    "INSTITUTION_ALREADY_EXISTS",
                    "Another institution with that name already exists."
            );
        }

        InstitutionType type = request.institutionType() == null || request.institutionType().isBlank()
                ? institution.getInstitutionType()
                : parseInstitutionType(request.institutionType());
        String normalizedWebsite = normalizeOptionalHttpUrl(request.websiteUrl());

        institution.updatePermittedFields(
                normalizedName,
                type,
                request.location().trim(),
                request.description().trim(),
                normalizedWebsite
        );
        Institution saved = institutionRepository.save(institution);

        auditTrailPort.record(
                user.id(),
                "INSTITUTION_UPDATED",
                "institution",
                saved.getId().toString(),
                saved.getVerificationStatus().name(),
                saved.getVerificationStatus().name(),
                "Updated institutional profile fields: " + saved.getName()
        );

        return InstitutionProfileResponse.from(saved, true,
                saved.isVerified() && canManageInstitutionRepresentatives(user, institutionId));
    }

    @Transactional(readOnly = true)
    public List<InstitutionRepresentativeResponse> listRepresentatives(UUID institutionId) {
        AuthenticatedUserSummary actor = currentUserPort.requireCurrentUser();
        Institution institution = requireInstitution(institutionId);
        institution.ensureVerifiedForPrivilegedAction();
        requireInstitutionManager(actor, institutionId);
        return representativeRepository.findAllByInstitutionIdOrderByAssignedAtAsc(institutionId)
                .stream()
                .map(InstitutionRepresentativeResponse::from)
                .toList();
    }

    public InstitutionRepresentativeResponse setRepresentative(UUID institutionId, InstitutionRepresentativeRequest request) {
        AuthenticatedUserSummary actor = currentUserPort.requireCurrentUser();
        Institution institution = institutionRepository.findByIdForUpdate(institutionId).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND, "INSTITUTION_NOT_FOUND", "Institutional profile was not found."));
        institution.ensureVerifiedForPrivilegedAction();
        requireInstitutionManager(actor, institutionId);
        RepresentativeScope scope;
        try {
            scope = RepresentativeScope.valueOf(request.permissionScope().trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_REPRESENTATIVE_SCOPE",
                    "Permission scope must be MANAGER, CURATOR_DELEGATE, or VIEWER.");
        }
        String status = request.status().trim().toUpperCase(Locale.ROOT);
        if (!"ACTIVE".equals(status) && !"REVOKED".equals(status)) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "INVALID_REPRESENTATIVE_STATUS",
                    "Representative status must be ACTIVE or REVOKED.");
        }
        InstitutionRepresentative representative = representativeRepository
                .findByInstitutionIdAndUserId(institutionId, request.userId())
                .orElseGet(() -> new InstitutionRepresentative(UUID.randomUUID(), institutionId,
                        request.userId(), scope, actor.id()));
        boolean removingManager = representative.getStatus().equals("ACTIVE")
                && representative.getPermissionScope() == RepresentativeScope.MANAGER
                && (!"ACTIVE".equals(status) || scope != RepresentativeScope.MANAGER);
        if (removingManager && representativeRepository.findAllByInstitutionIdAndStatus(institutionId, "ACTIVE")
                .stream()
                .filter(rep -> rep.getPermissionScope() == RepresentativeScope.MANAGER)
                .count() <= 1) {
            throw new DomainException(HttpStatus.CONFLICT, "LAST_INSTITUTION_MANAGER_REQUIRED",
                    "An institution must retain at least one active manager.");
        }
        if ("ACTIVE".equals(status)) {
            ensureActiveRepresentativeRole(request.userId(), actor.id());
        }
        String previous = representative.getPermissionScope() + "/" + representative.getStatus();
        representative.changePermission(scope, status);
        InstitutionRepresentative saved = representativeRepository.save(representative);
        auditTrailPort.record(actor.id(), "INSTITUTION_REPRESENTATIVE_PERMISSION_CHANGED", "institution",
                institutionId.toString(), previous, scope + "/" + status,
                "Representative permissions updated by an active institution manager.");
        return InstitutionRepresentativeResponse.from(saved);
    }

    /**
     * Enforces FR-GOV-003 invariant: unverified institutions cannot perform verified-only actions.
     */
    @Transactional(readOnly = true)
    public Institution requireVerifiedInstitution(UUID institutionId) {
        Institution institution = institutionRepository.findById(institutionId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "INSTITUTION_NOT_FOUND",
                        "Institutional profile was not found."
                ));
        institution.ensureVerifiedForPrivilegedAction();
        return institution;
    }

    private boolean canManageInstitution(AuthenticatedUserSummary user, UUID institutionId) {
        if (user.hasRole("ADMIN")) {
            return true;
        }
        if (!user.hasRole("INSTITUTION_REP")) {
            return false;
        }
        return representativeRepository
                .findByInstitutionIdAndUserIdAndStatus(institutionId, user.id(), "ACTIVE")
                .map(InstitutionRepresentative::canEditProfile)
                .orElse(false);
    }

    private Institution requireInstitution(UUID institutionId) {
        return institutionRepository.findById(institutionId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "INSTITUTION_NOT_FOUND",
                        "Institutional profile was not found."
                ));
    }

    private void requireInstitutionManager(AuthenticatedUserSummary actor, UUID institutionId) {
        if (!canManageInstitutionRepresentatives(actor, institutionId)) {
            throw new DomainException(HttpStatus.FORBIDDEN, "INSTITUTION_FORBIDDEN",
                    "Only an active institution manager can change representative permissions.");
        }
    }

    private boolean canManageInstitutionRepresentatives(AuthenticatedUserSummary actor, UUID institutionId) {
        return actor.hasRole("INSTITUTION_REP") && representativeRepository
                .findByInstitutionIdAndUserIdAndStatus(institutionId, actor.id(), "ACTIVE")
                .filter(rep -> rep.getPermissionScope() == RepresentativeScope.MANAGER)
                .isPresent();
    }

    private void ensureActiveRepresentativeRole(UUID userId, UUID actorId) {
        var currentRole = userRoleRepository.findByUserIdAndRoleType(userId, "INSTITUTION_REP");
        if (currentRole.isPresent() && !currentRole.get().isActive()) {
            throw new DomainException(HttpStatus.CONFLICT, "INSTITUTION_REP_ROLE_INACTIVE",
                    "An administrator must restore this institution representative role before it can be assigned.");
        }
        if (currentRole.isEmpty()) {
            roleAssignmentService.assignRole(userId, "INSTITUTION_REP", "ACTIVE", actorId,
                    "Institution representative permission assigned.");
        }
    }

    private InstitutionType parseInstitutionType(String rawType) {
        if (rawType == null || rawType.isBlank()) {
            return InstitutionType.GALLERY;
        }
        try {
            return InstitutionType.valueOf(rawType.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_INSTITUTION_TYPE",
                    "Unsupported institution type. Allowed: GALLERY, MUSEUM, ART_SPACE, FOUNDATION, CULTURAL_CENTER."
            );
        }
    }

    private VerificationStatus parseVerificationStatus(String rawStatus) {
        try {
            return VerificationStatus.valueOf(rawStatus.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_VERIFICATION_STATUS",
                    "Unsupported verification status filter."
            );
        }
    }

    private String normalizeOptionalHttpUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return null;
        }
        String trimmed = rawUrl.trim();
        URI uri;
        try {
            uri = URI.create(trimmed);
        } catch (IllegalArgumentException ex) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_URL",
                    "Website URL must be a valid http(s) URL."
            );
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if ((!"http".equals(scheme) && !"https".equals(scheme))
                || uri.getHost() == null || uri.getHost().isBlank()) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_URL",
                    "Website URL must start with http:// or https://."
            );
        }
        return trimmed;
    }
}

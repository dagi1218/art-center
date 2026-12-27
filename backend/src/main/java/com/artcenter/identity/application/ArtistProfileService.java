package com.artcenter.identity.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.api.ArtistPublicProfileResponse;
import com.artcenter.identity.api.CommissionRateDto;
import com.artcenter.identity.api.UpdateArtistProfileRequest;
import com.artcenter.identity.domain.ApplicationStatus;
import com.artcenter.identity.domain.ArtistApplication;
import com.artcenter.identity.domain.ArtistProfile;
import com.artcenter.identity.domain.CommissionRateItem;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.infrastructure.ArtistApplicationRepository;
import com.artcenter.identity.infrastructure.ArtistProfileRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Manages approved artists' public professional profiles and optional informational commission rates (ART-116).
 * Strictly enforces ARTIST authorization, visibility rules, and omission of private contact details.
 */
@Service
public class ArtistProfileService {

    private static final String ROLE_ARTIST = "ARTIST";
    private static final String ROLE_ADMIN = "ADMIN";
    private static final String STATE_ACTIVE = "ACTIVE";
    private static final String VISIBILITY_PRIVATE = "PRIVATE";

    private final CurrentUserPort currentUserPort;
    private final ArtistProfileRepository profileRepository;
    private final ArtistApplicationRepository applicationRepository;
    private final UserAccountRepository userAccountRepository;
    private final UserRoleRepository userRoleRepository;
    private final AuditTrailPort auditTrailPort;
    private final ProfessionalCredentialBadgeService credentialBadgeService;

    public ArtistProfileService(
            CurrentUserPort currentUserPort,
            ArtistProfileRepository profileRepository,
            ArtistApplicationRepository applicationRepository,
            UserAccountRepository userAccountRepository,
            UserRoleRepository userRoleRepository,
            AuditTrailPort auditTrailPort,
            ProfessionalCredentialBadgeService credentialBadgeService
    ) {
        this.currentUserPort = currentUserPort;
        this.profileRepository = profileRepository;
        this.applicationRepository = applicationRepository;
        this.userAccountRepository = userAccountRepository;
        this.userRoleRepository = userRoleRepository;
        this.auditTrailPort = auditTrailPort;
        this.credentialBadgeService = credentialBadgeService;
    }

    @Transactional(readOnly = true)
    public ArtistPublicProfileResponse getPublicProfile(UUID artistId) {
        if (!hasActiveArtistRole(artistId)) {
            throw new DomainException(
                    HttpStatus.NOT_FOUND,
                    "ARTIST_NOT_FOUND",
                    "No public artist profile was found for the given identifier."
            );
        }

        ArtistProfile profile = loadOrDefaultProfile(artistId);
        if (VISIBILITY_PRIVATE.equalsIgnoreCase(profile.getVisibility())) {
            Optional<AuthenticatedUserSummary> caller = currentUserPort.findCurrentUser();
            boolean authorized = caller.isPresent()
                    && (artistId.equals(caller.get().id()) || caller.get().hasRole(ROLE_ADMIN));
            if (!authorized) {
                throw new DomainException(
                        HttpStatus.NOT_FOUND,
                        "ARTIST_NOT_FOUND",
                        "No public artist profile was found for the given identifier."
                );
            }
        }

        return ArtistPublicProfileResponse.from(profile, credentialBadgeService.forUser(artistId));
    }

    @Transactional(readOnly = true)
    public ArtistPublicProfileResponse getMyProfile() {
        AuthenticatedUserSummary user = requireApprovedArtist();
        ArtistProfile profile = loadOrDefaultProfile(user.id());
        return ArtistPublicProfileResponse.from(profile, credentialBadgeService.forUser(user.id()));
    }

    @Transactional(readOnly = true)
    public Page<ArtistProfileSearchResult> searchPublic(String query, Pageable pageable) {
        return searchPublic(query, null, "RELEVANCE", pageable);
    }

    @Transactional(readOnly = true)
    public Page<ArtistProfileSearchResult> searchPublic(
            String query,
            String location,
            String sortOrder,
            Pageable pageable
    ) {
        return profileRepository.searchPublic(query, location, sortOrder, pageable)
                .map(profile -> new ArtistProfileSearchResult(
                        UUID.fromString(profile.getId()),
                        profile.getDisplayName(),
                        profile.getHeadline(),
                        profile.getPrimaryMedium(),
                        profile.getBio(),
                        profile.getLocation(),
                        profile.getCreatedAt().toInstant(),
                        profile.getUpdatedAt().toInstant()
                ));
    }

    @Transactional
    public ArtistPublicProfileResponse updateMyProfile(UpdateArtistProfileRequest request) {
        AuthenticatedUserSummary user = requireApprovedArtist();
        ArtistProfile profile = profileRepository.findById(user.id())
                .orElseGet(() -> buildSeedProfile(user.id()));

        String normalizedWebsite = request.websiteUrl() == null
                ? null
                : normalizeOptionalHttpUrl(request.websiteUrl(), "Website URL");
        List<String> normalizedSocial = request.socialLinks() == null
                ? null
                : normalizeUrlList(request.socialLinks(), false, "Social link");
        List<String> normalizedPortfolio = request.portfolioUrls() == null
                ? null
                : normalizeUrlList(request.portfolioUrls(), true, "Portfolio URL");

        String normalizedDisplayName = request.displayName() == null ? null : request.displayName().trim();
        if (normalizedDisplayName != null && normalizedDisplayName.length() < 2) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_DISPLAY_NAME",
                    "Display name must be at least 2 characters."
            );
        }

        if (request.startingCommissionEtb() != null
                && request.startingCommissionEtb().compareTo(BigDecimal.ZERO) < 0) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_COMMISSION_RATE",
                    "Starting commission rate cannot be negative."
            );
        }

        List<CommissionRateItem> rateItems = request.commissionRates() == null
                ? null
                : request.commissionRates().stream().map(this::validateAndConvertRate).toList();

        String visibility = request.visibility() == null
                ? null
                : request.visibility().trim().toUpperCase(Locale.ROOT);

        profile.updateDetails(
                normalizedDisplayName,
                request.headline() == null ? null : request.headline().trim(),
                request.bio() == null ? null : request.bio().trim(),
                request.location() == null ? null : request.location().trim(),
                request.primaryMedium() == null ? null : request.primaryMedium().trim(),
                normalizedWebsite,
                normalizedSocial,
                normalizedPortfolio,
                visibility
        );

        boolean clearStarting = Boolean.TRUE.equals(request.clearStartingCommission());
        profile.updateCommissionSettings(
                request.openForCommissions(),
                request.startingCommissionEtb(),
                clearStarting,
                request.commissionRatesNote() == null ? null : request.commissionRatesNote().trim(),
                rateItems
        );

        ArtistProfile saved = profileRepository.save(profile);

        auditTrailPort.record(
                user.id(),
                "ARTIST_PROFILE_UPDATED",
                "artist_profile",
                user.id().toString(),
                null,
                saved.getVisibility(),
                "Updated public artist profile and optional commission guidance."
        );

        return ArtistPublicProfileResponse.from(saved, credentialBadgeService.forUser(user.id()));
    }

    @Transactional
    public ArtistPublicProfileResponse clearMyCommissionRates() {
        AuthenticatedUserSummary user = requireApprovedArtist();
        ArtistProfile profile = profileRepository.findById(user.id())
                .orElseGet(() -> buildSeedProfile(user.id()));

        profile.clearCommissionRates();
        ArtistProfile saved = profileRepository.save(profile);

        auditTrailPort.record(
                user.id(),
                "ARTIST_COMMISSION_RATES_CLEARED",
                "artist_profile",
                user.id().toString(),
                null,
                "RATES_REMOVED",
                "Removed displayed commission rates and disabled open-for-commissions flag."
        );

        return ArtistPublicProfileResponse.from(saved, credentialBadgeService.forUser(user.id()));
    }

    private AuthenticatedUserSummary requireApprovedArtist() {
        AuthenticatedUserSummary user = currentUserPort.requireCurrentUser();
        if (!user.hasRole(ROLE_ARTIST)) {
            throw new DomainException(
                    HttpStatus.FORBIDDEN,
                    "ARTIST_ROLE_REQUIRED",
                    "Approved artist authorization is required to manage a public artist profile."
            );
        }
        return user;
    }

    private boolean hasActiveArtistRole(UUID userId) {
        return userRoleRepository.findByUserIdAndRoleType(userId, ROLE_ARTIST)
                .map(role -> STATE_ACTIVE.equalsIgnoreCase(role.getAuthorizationState()))
                .orElse(false);
    }

    private ArtistProfile loadOrDefaultProfile(UUID artistId) {
        return profileRepository.findById(artistId)
                .orElseGet(() -> buildSeedProfile(artistId));
    }

    private ArtistProfile buildSeedProfile(UUID artistId) {
        Optional<ArtistApplication> approvedApp = applicationRepository
                .findByApplicantIdAndStatus(artistId, ApplicationStatus.APPROVED);
        if (approvedApp.isPresent()) {
            ArtistApplication app = approvedApp.get();
            return new ArtistProfile(
                    artistId,
                    app.getDisplayName(),
                    null,
                    app.getStatement(),
                    app.getLocation(),
                    app.getPrimaryMedium(),
                    app.getWebsiteUrl(),
                    List.of(),
                    app.getPortfolioUrls()
            );
        }

        UserAccount account = userAccountRepository.findById(artistId)
                .orElseThrow(() -> new DomainException(
                        HttpStatus.NOT_FOUND,
                        "ARTIST_NOT_FOUND",
                        "Artist account was not found."
                ));
        String fullName = (account.getFirstName() + " " + account.getLastName()).trim();
        return new ArtistProfile(
                artistId,
                fullName.isBlank() ? "ArtCenter Artist" : fullName,
                null,
                null,
                null,
                null,
                null,
                List.of(),
                List.of()
        );
    }

    private CommissionRateItem validateAndConvertRate(CommissionRateDto dto) {
        if (dto.category() == null || dto.category().isBlank()) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_COMMISSION_RATE",
                    "Each commission rate requires a category label."
            );
        }
        if (dto.startingPriceEtb() == null || dto.startingPriceEtb().compareTo(BigDecimal.ZERO) < 0) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_COMMISSION_RATE",
                    "Commission rate starting price cannot be negative."
            );
        }
        return dto.toDomain();
    }

    private String normalizeOptionalHttpUrl(String rawUrl, String label) {
        String trimmed = rawUrl.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        validateUrl(trimmed, false, label);
        return trimmed;
    }

    private List<String> normalizeUrlList(List<String> rawUrls, boolean allowRelative, String label) {
        List<String> cleaned = rawUrls.stream()
                .filter(s -> s != null && !s.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
        for (String url : cleaned) {
            validateUrl(url, allowRelative, label);
        }
        return cleaned;
    }

    private void validateUrl(String url, boolean allowRelative, String label) {
        if (allowRelative && url.startsWith("/")) {
            return;
        }
        try {
            URI uri = URI.create(url);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            if ((!"http".equals(scheme) && !"https".equals(scheme)) || uri.getHost() == null) {
                throw new DomainException(
                        HttpStatus.BAD_REQUEST,
                        "INVALID_URL",
                        label + " must be a valid http(s) URL" + (allowRelative ? " or uploaded asset path." : ".")
                );
            }
        } catch (IllegalArgumentException ex) {
            throw new DomainException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_URL",
                    label + " must be a valid http(s) URL" + (allowRelative ? " or uploaded asset path." : ".")
            );
        }
    }
}

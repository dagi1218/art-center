package com.artcenter.identity.application;

import com.artcenter.identity.domain.ArtistProfile;
import com.artcenter.identity.domain.Institution;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.ArtistProfileRepository;
import com.artcenter.identity.infrastructure.InstitutionRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
public class ProfessionalAccountLookupAdapter implements ProfessionalAccountLookupPort {

    private final UserAccountRepository userAccountRepository;
    private final UserRoleRepository userRoleRepository;
    private final ArtistProfileRepository artistProfileRepository;
    private final InstitutionRepository institutionRepository;

    public ProfessionalAccountLookupAdapter(
            UserAccountRepository userAccountRepository,
            UserRoleRepository userRoleRepository,
            ArtistProfileRepository artistProfileRepository,
            InstitutionRepository institutionRepository
    ) {
        this.userAccountRepository = userAccountRepository;
        this.userRoleRepository = userRoleRepository;
        this.artistProfileRepository = artistProfileRepository;
        this.institutionRepository = institutionRepository;
    }

    @Override
    public Optional<ProfessionalAccountSummary> findPublicAccount(
            ProfessionalAccountType accountType,
            UUID accountId
    ) {
        if (accountType == null || accountId == null) {
            return Optional.empty();
        }

        return switch (accountType) {
            case ARTIST -> findPublicArtist(accountId);
            case CURATOR -> findPublicUser(accountId, "CURATOR")
                    .map(user -> userSummary(accountType, user));
            case INSTITUTION -> institutionRepository.findById(accountId)
                    .filter(institution -> !"REVOKED".equals(institution.getVerificationStatus().name()))
                    .map(institution -> new ProfessionalAccountSummary(
                            accountType, accountId, institution.getName()));
        };
    }

    private Optional<ProfessionalAccountSummary> findPublicArtist(UUID artistId) {
        Optional<UserAccount> user = findPublicUser(artistId, "ARTIST");
        if (user.isEmpty()) {
            return Optional.empty();
        }
        Optional<ArtistProfile> profile = artistProfileRepository.findById(artistId);
        if (profile.isEmpty()) {
            return Optional.of(userSummary(ProfessionalAccountType.ARTIST, user.get()));
        }
        return profile.filter(value -> "PUBLIC".equalsIgnoreCase(value.getVisibility()))
                .map(value -> new ProfessionalAccountSummary(
                        ProfessionalAccountType.ARTIST, artistId, value.getDisplayName()));
    }

    @Override
    public Set<UUID> findPublicAccountIds(ProfessionalAccountType accountType, Set<UUID> accountIds) {
        if (accountType == null || accountIds == null || accountIds.isEmpty()) {
            return Set.of();
        }
        if (accountType == ProfessionalAccountType.INSTITUTION) {
            return institutionRepository.findAllById(accountIds).stream()
                    .filter(institution -> !"REVOKED".equals(institution.getVerificationStatus().name()))
                    .map(Institution::getId)
                    .collect(Collectors.toUnmodifiableSet());
        }

        String roleType = accountType.name();
        Set<UUID> activeUserIds = userAccountRepository.findAllById(accountIds).stream()
                .filter(user -> "ACTIVE".equalsIgnoreCase(user.getAccountStatus()))
                .map(UserAccount::getId)
                .collect(Collectors.toSet());
        if (activeUserIds.isEmpty()) {
            return Set.of();
        }

        Set<UUID> authorizedUserIds = userRoleRepository
                .findAllByUserIdInAndRoleTypeAndAuthorizationState(activeUserIds, roleType, "ACTIVE")
                .stream()
                .map(UserRole::getUserId)
                .collect(Collectors.toSet());
        if (accountType == ProfessionalAccountType.CURATOR || authorizedUserIds.isEmpty()) {
            return Set.copyOf(authorizedUserIds);
        }

        List<ArtistProfile> profiles = artistProfileRepository.findAllByUserIdIn(authorizedUserIds);
        Set<UUID> profilesFound = profiles.stream()
                .map(ArtistProfile::getUserId)
                .collect(Collectors.toSet());
        Set<UUID> eligibleUserIds = profiles.stream()
                .filter(profile -> "PUBLIC".equalsIgnoreCase(profile.getVisibility()))
                .map(ArtistProfile::getUserId)
                .collect(Collectors.toCollection(HashSet::new));
        authorizedUserIds.stream()
                .filter(userId -> !profilesFound.contains(userId))
                .forEach(eligibleUserIds::add);
        return Set.copyOf(eligibleUserIds);
    }

    private Optional<UserAccount> findPublicUser(UUID userId, String roleType) {
        Optional<UserAccount> account = userAccountRepository.findById(userId)
                .filter(user -> "ACTIVE".equalsIgnoreCase(user.getAccountStatus()));
        if (account.isEmpty()) {
            return Optional.empty();
        }
        return userRoleRepository.findByUserIdAndRoleType(userId, roleType)
                .filter(UserRole::isActive)
                .map(ignored -> account.get());
    }

    private ProfessionalAccountSummary userSummary(ProfessionalAccountType accountType, UserAccount user) {
        String displayName = (user.getFirstName() + " " + user.getLastName()).trim();
        return new ProfessionalAccountSummary(
                accountType,
                user.getId(),
                displayName.isBlank() ? "ArtCenter Professional" : displayName
        );
    }
}

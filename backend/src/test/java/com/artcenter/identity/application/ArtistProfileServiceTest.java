package com.artcenter.identity.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.api.ArtistPublicProfileResponse;
import com.artcenter.identity.api.CommissionRateDto;
import com.artcenter.identity.api.UpdateArtistProfileRequest;
import com.artcenter.identity.domain.ApplicationStatus;
import com.artcenter.identity.domain.ArtistApplication;
import com.artcenter.identity.domain.ArtistProfile;
import com.artcenter.identity.infrastructure.ArtistApplicationRepository;
import com.artcenter.identity.infrastructure.ArtistProfileRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ArtistProfileServiceTest {

    @Mock
    private CurrentUserPort currentUserPort;
    @Mock
    private ArtistProfileRepository profileRepository;
    @Mock
    private ArtistApplicationRepository applicationRepository;
    @Mock
    private UserAccountRepository userAccountRepository;
    @Mock
    private ProfessionalCredentialStatusPort credentialStatuses;
    @Mock
    private AuditTrailPort auditTrailPort;
    @Mock
    private ProfessionalCredentialBadgeService credentialBadgeService;

    private ArtistProfileService service;

    @BeforeEach
    void setUp() {
        service = new ArtistProfileService(
                currentUserPort,
                profileRepository,
                applicationRepository,
                userAccountRepository,
                credentialStatuses,
                auditTrailPort,
                credentialBadgeService
        );
    }

    @Test
    void nonArtistCannotUpdateProfile() {
        UUID buyerId = UUID.randomUUID();
        when(currentUserPort.requireCurrentUser()).thenReturn(new AuthenticatedUserSummary(
                buyerId, "buyer@example.com", true, true, "ACTIVE", Set.of("BUYER")
        ));

        DomainException ex = assertThrows(DomainException.class, () -> service.updateMyProfile(
                new UpdateArtistProfileRequest(
                        "Buyer Name", null, "Bio", null, null, null,
                        null, null, null, null, null, null, null, null
                )
        ));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatus());
        assertEquals("ARTIST_ROLE_REQUIRED", ex.getCode());
    }

    @Test
    void publicProfileReturns404WhenUserIsNotApprovedArtist() {
        UUID applicantId = UUID.randomUUID();
        when(credentialStatuses.getStatus(ProfessionalAccountType.ARTIST, applicantId))
                .thenReturn(invalidArtistStatus());

        DomainException ex = assertThrows(DomainException.class, () -> service.getPublicProfile(applicantId));
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
    }

    @Test
    void publicProfileSeedsFromApprovedApplicationWhenNoCustomProfileSaved() {
        UUID artistId = UUID.randomUUID();
        when(credentialStatuses.getStatus(ProfessionalAccountType.ARTIST, artistId))
                .thenReturn(validArtistStatus());
        when(profileRepository.findById(artistId)).thenReturn(Optional.empty());

        ArtistApplication approvedApp = new ArtistApplication(
                UUID.randomUUID(),
                artistId,
                "Selamawit Bekele",
                "Addis Ababa",
                "Oil on Linen",
                "https://selam.art",
                List.of("https://selam.art/work1.jpg"),
                "Contemporary Ethiopian painter.",
                true,
                null
        );
        when(applicationRepository.findByApplicantIdAndStatus(artistId, ApplicationStatus.APPROVED))
                .thenReturn(Optional.of(approvedApp));
        when(credentialBadgeService.forUser(artistId)).thenReturn(List.of(new com.artcenter.identity.api.ProfessionalCredentialBadgeResponse(
                "ARTIST","Verified Artist","APPROVED",com.artcenter.identity.api.ProfessionalCredentialBadgeResponse.SCOPE)));

        ArtistPublicProfileResponse response = service.getPublicProfile(artistId);

        assertEquals(artistId, response.artistId());
        assertEquals("Selamawit Bekele", response.displayName());
        assertEquals("Oil on Linen", response.primaryMedium());
        assertTrue(response.verifiedArtist());
        assertFalse(response.openForCommissions());
        assertEquals(ArtistPublicProfileResponse.RATES_DISCLAIMER, response.commissionRatesDisclaimer());
    }

    @Test
    void privateProfileHiddenFromAnonymousCallersButVisibleToOwner() {
        UUID artistId = UUID.randomUUID();
        ArtistProfile privateProfile = new ArtistProfile(
                artistId, "Hidden Artist", null, "Bio", "Addis", "Sculpture", null, List.of(), List.of()
        );
        privateProfile.updateDetails(null, null, null, null, null, null, null, null, "PRIVATE");

        when(credentialStatuses.getStatus(ProfessionalAccountType.ARTIST, artistId))
                .thenReturn(validArtistStatus());
        when(profileRepository.findById(artistId)).thenReturn(Optional.of(privateProfile));
        when(currentUserPort.findCurrentUser()).thenReturn(Optional.empty());

        assertEquals(HttpStatus.NOT_FOUND,
                assertThrows(DomainException.class, () -> service.getPublicProfile(artistId)).getStatus());

        when(currentUserPort.findCurrentUser()).thenReturn(Optional.of(new AuthenticatedUserSummary(
                artistId, "artist@example.com", true, true, "ACTIVE", Set.of("ARTIST")
        )));
        ArtistPublicProfileResponse ownerView = service.getPublicProfile(artistId);
        assertEquals("PRIVATE", ownerView.visibility());
        assertEquals("Hidden Artist", ownerView.displayName());
    }

    @Test
    void approvedArtistCanPublishUpdateAndClearOptionalCommissionRates() {
        UUID artistId = UUID.randomUUID();
        ArtistProfile existing = new ArtistProfile(
                artistId, "Meron T.", null, "Initial bio", "Addis Ababa", "Acrylic", null, List.of(), List.of()
        );
        when(currentUserPort.requireCurrentUser()).thenReturn(new AuthenticatedUserSummary(
                artistId, "meron@example.com", true, true, "ACTIVE", Set.of("BUYER", "ARTIST")
        ));
        when(credentialStatuses.getStatus(ProfessionalAccountType.ARTIST, artistId))
                .thenReturn(validArtistStatus());
        when(credentialBadgeService.forUser(artistId)).thenReturn(List.of());
        when(profileRepository.findById(artistId)).thenReturn(Optional.of(existing));
        when(profileRepository.save(any(ArtistProfile.class))).thenAnswer(inv -> inv.getArgument(0));

        ArtistPublicProfileResponse updated = service.updateMyProfile(new UpdateArtistProfileRequest(
                "Meron Tadesse",
                "Mixed-media portraitist",
                "Working across Addis Ababa and Nairobi.",
                "Addis Ababa",
                "Acrylic & Ink",
                "https://meron.example.com",
                List.of("https://instagram.com/meron"),
                List.of("https://meron.example.com/portfolio/1"),
                true,
                new BigDecimal("18000"),
                false,
                "Pricing depends on canvas size and framing.",
                List.of(new CommissionRateDto(
                        "Custom Portrait",
                        new BigDecimal("18000"),
                        "per canvas (60x80cm)",
                        "3-4 weeks",
                        "50% deposit after sketch approval."
                )),
                "PUBLIC"
        ));

        assertEquals("Meron Tadesse", updated.displayName());
        assertTrue(updated.openForCommissions());
        assertEquals(new BigDecimal("18000"), updated.startingCommissionEtb());
        assertEquals(1, updated.commissionRates().size());
        verify(auditTrailPort).record(
                eq(artistId),
                eq("ARTIST_PROFILE_UPDATED"),
                eq("artist_profile"),
                eq(artistId.toString()),
                any(),
                eq("PUBLIC"),
                any()
        );

        ArtistPublicProfileResponse cleared = service.clearMyCommissionRates();
        assertFalse(cleared.openForCommissions());
        assertNull(cleared.startingCommissionEtb());
        assertTrue(cleared.commissionRates().isEmpty());
        verify(auditTrailPort).record(
                eq(artistId),
                eq("ARTIST_COMMISSION_RATES_CLEARED"),
                eq("artist_profile"),
                eq(artistId.toString()),
                any(),
                eq("RATES_REMOVED"),
                any()
        );
    }

    @Test
    void invalidWebsiteUrlRejectedWithBadRequest() {
        UUID artistId = UUID.randomUUID();
        when(currentUserPort.requireCurrentUser()).thenReturn(new AuthenticatedUserSummary(
                artistId, "artist@example.com", true, true, "ACTIVE", Set.of("ARTIST")
        ));
        when(credentialStatuses.getStatus(ProfessionalAccountType.ARTIST, artistId))
                .thenReturn(validArtistStatus());
        when(profileRepository.findById(artistId)).thenReturn(Optional.of(new ArtistProfile(
                artistId, "Artist", null, null, null, null, null, List.of(), List.of()
        )));

        DomainException ex = assertThrows(DomainException.class, () -> service.updateMyProfile(
                new UpdateArtistProfileRequest(
                        null, null, null, null, null, "javascript:alert(1)",
                        null, null, null, null, null, null, null, null
                )
        ));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatus());
        assertEquals("INVALID_URL", ex.getCode());
    }

    private ProfessionalCredentialStatus validArtistStatus() {
        return new ProfessionalCredentialStatus(ProfessionalAccountType.ARTIST,
                CredentialState.APPROVED, "APPROVED", "ACTIVE", true);
    }

    private ProfessionalCredentialStatus invalidArtistStatus() {
        return new ProfessionalCredentialStatus(ProfessionalAccountType.ARTIST,
                CredentialState.SUSPENDED, "APPROVED", "SUSPENDED", false);
    }
}

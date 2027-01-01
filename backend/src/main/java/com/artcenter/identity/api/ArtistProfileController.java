package com.artcenter.identity.api;

import com.artcenter.identity.application.ArtistProfileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Endpoints for approved artist professional profiles and optional commission rates (ART-116).
 */
@RestController
@RequestMapping("/api/v1/artists")
@Tag(name = "Onboarding", description = "Artist professional profiles and commission pricing guidance")
public class ArtistProfileController {

    private final ArtistProfileService profileService;

    public ArtistProfileController(ArtistProfileService profileService) {
        this.profileService = profileService;
    }

    @GetMapping("/me/profile")
    @PreAuthorize("hasRole('ARTIST')")
    @Operation(summary = "View the authenticated approved artist's professional profile (ART-116)")
    public ArtistPublicProfileResponse getMyProfile() {
        return profileService.getMyProfile();
    }

    @PatchMapping("/me/profile")
    @PreAuthorize("hasRole('ARTIST')")
    @Operation(summary = "Update approved artist's professional profile & commission rates (ART-116)")
    public ArtistPublicProfileResponse updateMyProfile(@Valid @RequestBody UpdateArtistProfileRequest request) {
        return profileService.updateMyProfile(request);
    }

    @DeleteMapping("/me/commission-rates")
    @PreAuthorize("hasRole('ARTIST')")
    @Operation(summary = "Remove displayed optional commission rates and reset commission flag (ART-116)")
    public ArtistPublicProfileResponse clearMyCommissionRates() {
        return profileService.clearMyCommissionRates();
    }

    @GetMapping("/{artistId}")
    @Operation(summary = "Public artist profile, verification badge & commission rates (ART-82, ART-116)")
    public ArtistPublicProfileResponse getPublicProfile(@PathVariable UUID artistId) {
        return profileService.getPublicProfile(artistId);
    }
}

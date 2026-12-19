package com.artcenter.artwork.application;

import com.artcenter.artwork.api.ArtworkResponse;
import com.artcenter.artwork.api.CreateArtworkRequest;
import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.domain.LifecycleState;
import com.artcenter.artwork.domain.Visibility;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.application.ArtistDisplayNamePort;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ArtworkServiceTest {

    private static final String DEFAULT_IMAGE = "/images/artworks/art-01.jpg";

    @Mock
    private ArtworkRepository artworkRepository;

    @Mock
    private CurrentUserPort currentUserPort;

    @Mock
    private ArtistDisplayNamePort artistDisplayNamePort;

    @InjectMocks
    private ArtworkService artworkService;

    private AuthenticatedUserSummary user(Set<String> roles) {
        return user("artist@example.com", roles);
    }

    private AuthenticatedUserSummary user(String email, Set<String> roles) {
        return new AuthenticatedUserSummary(UUID.randomUUID(), email, true, true, "ACTIVE", roles);
    }

    private CreateArtworkRequest request(int year, LocalDate creationDate, String imageUrl) {
        return new CreateArtworkRequest(
                "  Sunrise  ", "Oil on canvas", "60 x 80 cm", year, new BigDecimal("48000"),
                " Painting ", " A study of light. ", imageUrl, true,
                creationDate, List.of(" Abstract ", "abstract", "Landscape"));
    }

    private CreateArtworkRequest requestWithTags(List<String> tags) {
        return new CreateArtworkRequest(
                "Sunrise", "Oil", "10 x 10 cm", 2024, new BigDecimal("100"),
                null, null, null, null, null, tags);
    }

    private void stubCaller(AuthenticatedUserSummary caller) {
        when(currentUserPort.requireCurrentUser()).thenReturn(caller);
    }

    private void stubSave() {
        when(artworkRepository.save(any(Artwork.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private Artwork savedArtwork() {
        ArgumentCaptor<Artwork> captor = ArgumentCaptor.forClass(Artwork.class);
        verify(artworkRepository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void approvedArtistCreatesDraftOwnedByCaller() {
        AuthenticatedUserSummary artist = user(Set.of("ARTIST"));
        stubCaller(artist);
        when(artistDisplayNamePort.findApprovedDisplayName(artist.id()))
                .thenReturn(Optional.of("Selamawit Tadesse"));
        stubSave();

        ArtworkResponse response = artworkService.createDraft(
                request(2024, LocalDate.of(2024, 5, 1), "/images/artworks/art-02.jpg"));

        assertThat(response.artistId()).isEqualTo(artist.id());
        assertThat(response.artistName()).isEqualTo("Selamawit Tadesse");
        assertThat(response.lifecycleState()).isEqualTo("DRAFT");
        assertThat(response.visibility()).isEqualTo("PRIVATE");
        assertThat(response.title()).isEqualTo("Sunrise");
        assertThat(response.year()).isEqualTo(2024);
        assertThat(response.priceEtb()).isEqualByComparingTo("48000");
        assertThat(response.status()).isEqualTo("Available");
        assertThat(response.category()).isEqualTo("Painting");
        assertThat(response.creationDate()).isEqualTo(LocalDate.of(2024, 5, 1));
        assertThat(response.tags()).containsExactly("abstract", "landscape");
        assertThat(response.authenticityConfirmed()).isTrue();
        assertThat(response.imageUrl()).isEqualTo("/images/artworks/art-02.jpg");
    }

    @Test
    void userWithoutArtistRoleIsRejectedWith403() {
        stubCaller(user(Set.of("BUYER")));

        assertThatThrownBy(() -> artworkService.createDraft(request(2024, null, null)))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(de.getCode()).isEqualTo("ARTIST_APPROVAL_REQUIRED");
                });

        verify(artworkRepository, never()).save(any());
        verifyNoInteractions(artistDisplayNamePort);
    }

    @Test
    void adminWithoutArtistRoleIsRejectedWith403() {
        stubCaller(user(Set.of("ADMIN")));

        assertThatThrownBy(() -> artworkService.createDraft(request(2024, null, null)))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getStatus())
                        .isEqualTo(HttpStatus.FORBIDDEN));

        verify(artworkRepository, never()).save(any());
    }

    @Test
    void creationDateOutsideGivenYearIsRejectedWith400() {
        stubCaller(user(Set.of("ARTIST")));

        assertThatThrownBy(() -> artworkService.createDraft(
                request(2024, LocalDate.of(2023, 5, 1), null)))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(de.getCode()).isEqualTo("INVALID_ARTWORK_DATE");
                });

        verify(artworkRepository, never()).save(any());
    }

    @Test
    void creationDateOnFirstAndLastDayOfYearIsAccepted() {
        stubCaller(user(Set.of("ARTIST")));
        stubSave();

        ArtworkResponse first = artworkService.createDraft(
                request(2024, LocalDate.of(2024, 1, 1), null));
        ArtworkResponse last = artworkService.createDraft(
                request(2024, LocalDate.of(2024, 12, 31), null));

        assertThat(first.creationDate()).isEqualTo(LocalDate.of(2024, 1, 1));
        assertThat(last.creationDate()).isEqualTo(LocalDate.of(2024, 12, 31));
    }

    @Test
    void savedEntityIsLockedToPrivateDraftAndOwnedByCaller() {
        AuthenticatedUserSummary artist = user(Set.of("ARTIST"));
        stubCaller(artist);
        stubSave();

        artworkService.createDraft(request(2024, LocalDate.of(2024, 5, 1), null));

        Artwork saved = savedArtwork();
        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getArtistId()).isEqualTo(artist.id());
        assertThat(saved.getLifecycleState()).isEqualTo(LifecycleState.DRAFT);
        assertThat(saved.getVisibility()).isEqualTo(Visibility.PRIVATE);
        assertThat(saved.getCommercialStatus()).isEqualTo("Available");
        assertThat(saved.getYearCreated()).isEqualTo(2024);
        assertThatCode(saved::ensurePrivateDraftInvariant).doesNotThrowAnyException();
    }

    @Test
    void nullOptionalFieldsAreHandled() {
        stubCaller(user(Set.of("ARTIST")));
        stubSave();

        ArtworkResponse response = artworkService.createDraft(requestWithTags(null));

        assertThat(response.category()).isNull();
        assertThat(response.description()).isNull();
        assertThat(response.creationDate()).isNull();
        assertThat(response.tags()).isEmpty();
        assertThat(response.authenticityConfirmed()).isFalse();
        assertThat(response.imageUrl()).isEqualTo(DEFAULT_IMAGE);
    }

    @Test
    void blankOptionalTextBecomesNullAndBlankImageUsesDefault() {
        stubCaller(user(Set.of("ARTIST")));
        stubSave();

        ArtworkResponse response = artworkService.createDraft(new CreateArtworkRequest(
                "Sunrise", "Oil", "10 x 10 cm", 2024, new BigDecimal("100"),
                "   ", "   ", "   ", false, null, List.of()));

        assertThat(response.category()).isNull();
        assertThat(response.description()).isNull();
        assertThat(response.imageUrl()).isEqualTo(DEFAULT_IMAGE);
        assertThat(response.tags()).isEmpty();
    }

    @Test
    void tagsAreTrimmedLowercasedAndDeduplicated() {
        stubCaller(user(Set.of("ARTIST")));
        stubSave();

        artworkService.createDraft(requestWithTags(List.of("  Red ", "RED", "red", "Blue")));

        assertThat(savedArtwork().getTags()).containsExactlyInAnyOrder("red", "blue");
    }

    @Test
    void artistWithoutApprovedApplicationFallsBackToEmailPrefix() {
        stubCaller(user(Set.of("ARTIST")));
        stubSave();

        ArtworkResponse response = artworkService.createDraft(request(2024, null, null));

        assertThat(response.artistName()).isEqualTo("artist");
    }

    @Test
    void blankDisplayNameFallsBackToEmailPrefix() {
        AuthenticatedUserSummary artist = user(Set.of("ARTIST"));
        stubCaller(artist);
        when(artistDisplayNamePort.findApprovedDisplayName(artist.id()))
                .thenReturn(Optional.of("   "));
        stubSave();

        ArtworkResponse response = artworkService.createDraft(request(2024, null, null));

        assertThat(response.artistName()).isEqualTo("artist");
    }

    @Test
    void overlongDisplayNameIsTruncatedTo120Characters() {
        AuthenticatedUserSummary artist = user(Set.of("ARTIST"));
        stubCaller(artist);
        when(artistDisplayNamePort.findApprovedDisplayName(artist.id()))
                .thenReturn(Optional.of("A".repeat(200)));
        stubSave();

        ArtworkResponse response = artworkService.createDraft(request(2024, null, null));

        assertThat(response.artistName()).hasSize(120);
    }

    @Test
    void emailWithoutAtSignIsUsedAsIsForFallbackName() {
        stubCaller(user("artistemail", Set.of("ARTIST")));
        stubSave();

        ArtworkResponse response = artworkService.createDraft(request(2024, null, null));

        assertThat(response.artistName()).isEqualTo("artistemail");
    }

    @Test
    void unauthenticatedCallerIsRejectedAndNothingIsSaved() {
        when(currentUserPort.requireCurrentUser()).thenThrow(new DomainException(
                HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Authentication is required."));

        assertThatThrownBy(() -> artworkService.createDraft(request(2024, null, null)))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getCode())
                        .isEqualTo("UNAUTHENTICATED"));

        verify(artworkRepository, never()).save(any());
        verifyNoInteractions(artistDisplayNamePort);
    }

    @Test
    void missingImageUsesDefaultPlaceholder() {
        stubCaller(user(Set.of("ARTIST")));
        stubSave();

        ArtworkResponse response = artworkService.createDraft(request(2024, null, null));

        assertThat(response.imageUrl()).isEqualTo(DEFAULT_IMAGE);
    }
}
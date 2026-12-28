package com.artcenter.artwork.application;

import com.artcenter.artwork.api.MediaAssetResponse;
import com.artcenter.artwork.domain.Artwork;
import com.artcenter.artwork.domain.LifecycleState;
import com.artcenter.artwork.domain.MediaAsset;
import com.artcenter.artwork.domain.Visibility;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.artwork.infrastructure.MediaAssetRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.common.ports.MediaStorageException;
import com.artcenter.common.ports.MediaStoragePort;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ArtworkMediaServiceTest {

    @Mock private ArtworkRepository artworkRepository;
    @Mock private MediaAssetRepository mediaAssetRepository;
    @Mock private MediaStoragePort mediaStoragePort;
    @Mock private MediaFileValidator mediaFileValidator;
    @Mock private CurrentUserPort currentUserPort;
    @org.mockito.Spy private ArtworkVisibilityPolicy visibilityPolicy = new ArtworkVisibilityPolicy();
    @InjectMocks private ArtworkMediaService service;

    private static final byte[] PNG = new byte[]{(byte) 0x89, 'P', 'N', 'G', 1, 2, 3};

    private AuthenticatedUserSummary user(Set<String> roles) {
        return new AuthenticatedUserSummary(UUID.randomUUID(), "artist@example.com", true, true, "ACTIVE", roles);
    }

    private Artwork draft(UUID artistId) {
        return Artwork.createDraft(UUID.randomUUID(), artistId, "Artist", "T", "Oil", "10x10",
                2024, LocalDate.of(2024, 5, 1), new BigDecimal("100"),
                null, null, "/images/artworks/art-01.jpg", false, Set.of());
    }

    private MockMultipartFile file() {
        return new MockMultipartFile("file", "a.png", "image/png", PNG);
    }

    @Test
    void uploadStoresValidatesAndPersistsThenReturnsResponse() {
        AuthenticatedUserSummary artist = user(Set.of("ARTIST"));
        Artwork artwork = draft(artist.id());
        when(currentUserPort.requireCurrentUser()).thenReturn(artist);
        when(artworkRepository.findById(artwork.getId())).thenReturn(Optional.of(artwork));
        when(mediaFileValidator.validate(eq("a.png"), eq("image/png"), any())).thenReturn("image/png");
        MediaStoragePort.StoredMedia stored = new MediaStoragePort.StoredMedia("artworks/obj", "https://cloud/x", PNG.length, "image/png");
        when(mediaStoragePort.store(anyString(), eq("a.png"), eq("image/png"), any())).thenReturn(stored);
        when(mediaAssetRepository.save(any(MediaAsset.class))).thenAnswer(inv -> inv.getArgument(0));

        MediaAssetResponse resp = service.upload(artwork.getId(), file());

        assertThat(resp.id()).isNotNull();
        assertThat(resp.mimeType()).isEqualTo("image/png");
        assertThat(resp.sizeBytes()).isEqualTo(PNG.length);
        assertThat(resp.url()).contains("/api/v1/artworks/" + artwork.getId() + "/media/");
        verify(mediaStoragePort).store(anyString(), eq("a.png"), eq("image/png"), any());
        verify(mediaAssetRepository).save(any(MediaAsset.class));
        verify(artworkRepository).save(artwork);
    }

    @Test
    void uploadRejectsNonArtistBeforeAnyStorage() {
        AuthenticatedUserSummary buyer = user(Set.of("BUYER"));
        when(currentUserPort.requireCurrentUser()).thenReturn(buyer);

        assertThatThrownBy(() -> service.upload(UUID.randomUUID(), file()))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(de.getCode()).isEqualTo("ARTIST_APPROVAL_REQUIRED");
                });
        verify(mediaStoragePort, never()).store(any(), any(), any(), any());
        verify(mediaAssetRepository, never()).save(any());
    }

    @Test
    void uploadRejectsWhenCallerDoesNotOwnArtwork() {
        AuthenticatedUserSummary artist = user(Set.of("ARTIST"));
        Artwork someoneElses = draft(UUID.randomUUID());
        when(currentUserPort.requireCurrentUser()).thenReturn(artist);
        when(artworkRepository.findById(someoneElses.getId())).thenReturn(Optional.of(someoneElses));

        assertThatThrownBy(() -> service.upload(someoneElses.getId(), file()))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getCode()).isEqualTo("ARTWORK_NOT_OWNED"));
        verify(mediaStoragePort, never()).store(any(), any(), any(), any());
    }

    @Test
    void uploadReturns404WhenArtworkMissing() {
        AuthenticatedUserSummary artist = user(Set.of("ARTIST"));
        when(currentUserPort.requireCurrentUser()).thenReturn(artist);
        UUID id = UUID.randomUUID();
        when(artworkRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.upload(id, file()))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(de.getCode()).isEqualTo("ARTWORK_NOT_FOUND");
                });
    }

    @Test
    void providerFailureReturns502AndNeverPersists() {
        AuthenticatedUserSummary artist = user(Set.of("ARTIST"));
        Artwork artwork = draft(artist.id());
        when(currentUserPort.requireCurrentUser()).thenReturn(artist);
        when(artworkRepository.findById(artwork.getId())).thenReturn(Optional.of(artwork));
        when(mediaFileValidator.validate(any(), any(), any())).thenReturn("image/png");
        when(mediaStoragePort.store(any(), any(), any(), any()))
                .thenThrow(new MediaStorageException("provider down"));

        assertThatThrownBy(() -> service.upload(artwork.getId(), file()))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.BAD_GATEWAY);
                    assertThat(de.getCode()).isEqualTo("MEDIA_UPLOAD_FAILED");
                });
        verify(mediaAssetRepository, never()).save(any());
        verify(artworkRepository, never()).save(any());
    }

    @Test
    void persistenceFailureAfterStoreDeletesStoredObject() {
        AuthenticatedUserSummary artist = user(Set.of("ARTIST"));
        Artwork artwork = draft(artist.id());
        when(currentUserPort.requireCurrentUser()).thenReturn(artist);
        when(artworkRepository.findById(artwork.getId())).thenReturn(Optional.of(artwork));
        when(mediaFileValidator.validate(any(), any(), any())).thenReturn("image/png");
        MediaStoragePort.StoredMedia stored = new MediaStoragePort.StoredMedia("artworks/obj", "https://cloud/x", PNG.length, "image/png");
        when(mediaStoragePort.store(any(), any(), any(), any())).thenReturn(stored);
        when(mediaAssetRepository.save(any(MediaAsset.class))).thenThrow(new RuntimeException("db down"));

        assertThatThrownBy(() -> service.upload(artwork.getId(), file()))
                .isInstanceOf(RuntimeException.class);

        verify(mediaStoragePort).delete("artworks/obj");
    }

    @Test
    void downloadPublicArtworkStreamsBytesWithoutAuth() {
        Artwork publicArtwork = draft(UUID.randomUUID());
        publicArtwork.publish(Visibility.PUBLIC);
        when(artworkRepository.findById(publicArtwork.getId())).thenReturn(Optional.of(publicArtwork));
        MediaAsset asset = MediaAsset.of(publicArtwork.getId(), "artworks/obj", "https://cloud/x", "image/png", PNG.length);
        when(mediaAssetRepository.findByIdAndArtworkId(asset.getId(), publicArtwork.getId())).thenReturn(Optional.of(asset));
        when(mediaStoragePort.load("artworks/obj")).thenReturn(PNG);

        ArtworkMediaService.DownloadedMedia media = service.download(publicArtwork.getId(), asset.getId());

        assertThat(media.bytes()).containsExactly(PNG);
        assertThat(media.contentType()).isEqualTo("image/png");
        verify(currentUserPort, never()).requireCurrentUser();
    }

    @Test
    void downloadPrivateArtworkRejectsUnauthenticated() {
        Artwork artwork = draft(UUID.randomUUID());
        MediaAsset asset = MediaAsset.of(artwork.getId(), "artworks/obj", "https://cloud/x", "image/png", PNG.length);
        when(artworkRepository.findById(artwork.getId())).thenReturn(Optional.of(artwork));
        when(mediaAssetRepository.findByIdAndArtworkId(asset.getId(), artwork.getId())).thenReturn(Optional.of(asset));
        when(currentUserPort.requireCurrentUser()).thenThrow(new DomainException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "no"));

        assertThatThrownBy(() -> service.download(artwork.getId(), asset.getId()))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getCode()).isEqualTo("UNAUTHENTICATED"));
        verify(mediaStoragePort, never()).load(anyString());
    }

    @Test
    void downloadPrivateArtworkRejectsNonOwnerNonAdmin() {
        Artwork artwork = draft(UUID.randomUUID());
        MediaAsset asset = MediaAsset.of(artwork.getId(), "artworks/obj", "https://cloud/x", "image/png", PNG.length);
        AuthenticatedUserSummary stranger = user(Set.of("ARTIST"));
        when(artworkRepository.findById(artwork.getId())).thenReturn(Optional.of(artwork));
        when(mediaAssetRepository.findByIdAndArtworkId(asset.getId(), artwork.getId())).thenReturn(Optional.of(asset));
        when(currentUserPort.requireCurrentUser()).thenReturn(stranger);

        assertThatThrownBy(() -> service.download(artwork.getId(), asset.getId()))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(de.getCode()).isEqualTo("ARTWORK_NOT_OWNED");
                });
    }

    @Test
    void downloadPrivateArtworkAllowsAdmin() {
        Artwork artwork = draft(UUID.randomUUID());
        MediaAsset asset = MediaAsset.of(artwork.getId(), "artworks/obj", "https://cloud/x", "image/png", PNG.length);
        AuthenticatedUserSummary admin = user(Set.of("ADMIN"));
        when(artworkRepository.findById(artwork.getId())).thenReturn(Optional.of(artwork));
        when(mediaAssetRepository.findByIdAndArtworkId(asset.getId(), artwork.getId())).thenReturn(Optional.of(asset));
        when(currentUserPort.requireCurrentUser()).thenReturn(admin);
        when(mediaStoragePort.load("artworks/obj")).thenReturn(PNG);

        assertThat(service.download(artwork.getId(), asset.getId()).bytes()).containsExactly(PNG);
    }

    @Test
    void downloadMissingAssetReturns404() {
        Artwork artwork = draft(UUID.randomUUID());
        when(artworkRepository.findById(artwork.getId())).thenReturn(Optional.of(artwork));
        UUID assetId = UUID.randomUUID();
        when(mediaAssetRepository.findByIdAndArtworkId(assetId, artwork.getId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.download(artwork.getId(), assetId))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getCode()).isEqualTo("MEDIA_NOT_FOUND"));
    }

    @Test
    void downloadModerationRestrictedArtworkRejectsNonOwner() {
        Artwork artwork = draft(UUID.randomUUID());
        artwork.restrictForModeration();

        MediaAsset asset = MediaAsset.of(
                artwork.getId(), "artworks/obj", "https://cloud/x",
                "image/png", PNG.length
        );

        AuthenticatedUserSummary stranger = user(Set.of("ARTIST"));

        when(artworkRepository.findById(artwork.getId()))
                .thenReturn(Optional.of(artwork));
        when(mediaAssetRepository.findByIdAndArtworkId(asset.getId(), artwork.getId()))
                .thenReturn(Optional.of(asset));
        when(currentUserPort.requireCurrentUser()).thenReturn(stranger);

        assertThatThrownBy(() -> service.download(artwork.getId(), asset.getId()))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(de.getCode()).isEqualTo("ARTWORK_NOT_OWNED");
                });

        verify(mediaStoragePort, never()).load(anyString());
    }

    @Test
    void downloadUnlistedPublishedArtworkAllowsAnonymousDirectAccess() {
        Artwork artwork = draft(UUID.randomUUID());
        artwork.publish(Visibility.UNLISTED);
        MediaAsset asset = MediaAsset.of(artwork.getId(), "artworks/obj", "https://cloud/x", "image/png", PNG.length);
        when(artworkRepository.findById(artwork.getId())).thenReturn(Optional.of(artwork));
        when(mediaAssetRepository.findByIdAndArtworkId(asset.getId(), artwork.getId())).thenReturn(Optional.of(asset));
        when(mediaStoragePort.load("artworks/obj")).thenReturn(PNG);

        assertThat(service.download(artwork.getId(), asset.getId()).bytes()).containsExactly(PNG);
    }

    @Test
    void downloadArchivedOrAdministrativelyRestrictedArtworkHidesFromAnonymousCallers() {
        Artwork archived = draft(UUID.randomUUID());
        archived.publish(Visibility.PUBLIC);
        archived.archive();
        MediaAsset archivedAsset = MediaAsset.of(archived.getId(), "artworks/obj", "https://cloud/x", "image/png", PNG.length);
        when(artworkRepository.findById(archived.getId())).thenReturn(Optional.of(archived));
        when(mediaAssetRepository.findByIdAndArtworkId(archivedAsset.getId(), archived.getId())).thenReturn(Optional.of(archivedAsset));
        when(currentUserPort.requireCurrentUser()).thenThrow(new DomainException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "no"));

        assertThatThrownBy(() -> service.download(archived.getId(), archivedAsset.getId()))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getCode()).isEqualTo("ARTWORK_NOT_FOUND"));

        Artwork restricted = draft(UUID.randomUUID());
        restricted.publish(Visibility.PUBLIC);
        restricted.setAdministrativeRestriction(true, "Policy review");
        MediaAsset restrictedAsset = MediaAsset.of(restricted.getId(), "artworks/obj", "https://cloud/x", "image/png", PNG.length);
        when(artworkRepository.findById(restricted.getId())).thenReturn(Optional.of(restricted));
        when(mediaAssetRepository.findByIdAndArtworkId(restrictedAsset.getId(), restricted.getId())).thenReturn(Optional.of(restrictedAsset));

        assertThatThrownBy(() -> service.download(restricted.getId(), restrictedAsset.getId()))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getCode()).isEqualTo("ARTWORK_NOT_FOUND"));
        verify(mediaStoragePort, never()).load(anyString());
    }

    @Test
    void downloadModerationRestrictedArtworkAllowsOwner() {
        Artwork artwork = draft(UUID.randomUUID());
        artwork.restrictForModeration();

        MediaAsset asset = MediaAsset.of(
                artwork.getId(), "artworks/obj", "https://cloud/x",
                "image/png", PNG.length
        );

        AuthenticatedUserSummary owner = new AuthenticatedUserSummary(
                artwork.getArtistId(), "owner@example.com",
                true, true, "ACTIVE", Set.of("ARTIST")
        );

        when(artworkRepository.findById(artwork.getId()))
                .thenReturn(Optional.of(artwork));
        when(mediaAssetRepository.findByIdAndArtworkId(asset.getId(), artwork.getId()))
                .thenReturn(Optional.of(asset));
        when(currentUserPort.requireCurrentUser()).thenReturn(owner);
        when(mediaStoragePort.load("artworks/obj")).thenReturn(PNG);

        ArtworkMediaService.DownloadedMedia media =
                service.download(artwork.getId(), asset.getId());

        assertThat(media.bytes()).containsExactly(PNG);
    }
}
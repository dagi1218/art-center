package com.artcenter.artwork.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.artwork.api.SensitiveArtworkChangeRequest;
import com.artcenter.artwork.domain.*;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.artwork.infrastructure.SensitiveArtworkChangeRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SensitiveArtworkChangeServiceTest {
    private final UUID ownerId = UUID.randomUUID();
    private final UUID artworkId = UUID.randomUUID();
    @Mock private ArtworkRepository artworks;
    @Mock private SensitiveArtworkChangeRepository changes;
    @Mock private CurrentUserPort currentUser;
    @Mock private AuditTrailPort auditTrail;
    private SensitiveArtworkChangeService service;

    @BeforeEach
    void setUp() { service = new SensitiveArtworkChangeService(artworks, changes, currentUser, auditTrail); }

    @Test
    void sensitiveChangeStaysPendingAndDoesNotReplaceCurrentValue() {
        Artwork artwork = artwork();
        asArtist(ownerId);
        when(artworks.findById(artworkId)).thenReturn(Optional.of(artwork));
        when(changes.save(any(SensitiveArtworkChange.class))).thenAnswer(invocation -> invocation.getArgument(0));

        SensitiveArtworkChange pending = service.request(artworkId, new SensitiveArtworkChangeRequest(
                SensitiveChangeType.OWNERSHIP, "Transferred to my studio", "evidence:deed-17"));

        assertThat(pending.getStatus()).isEqualTo(SensitiveChangeStatus.PENDING);
        assertThat(artwork.getOwnershipDetails()).isNull();
        assertThat(artwork.isAuthenticityConfirmed()).isFalse();
    }

    @Test
    void adminApprovalAppliesSensitiveChangeAndRecordsDecision() {
        Artwork artwork = artwork();
        UUID reviewerId = UUID.randomUUID();
        SensitiveArtworkChange pending = new SensitiveArtworkChange(UUID.randomUUID(), artworkId, ownerId,
                SensitiveChangeType.OWNERSHIP, "Transferred to my studio", "evidence:deed-17");
        asAdmin(reviewerId);
        when(changes.findById(pending.getId())).thenReturn(Optional.of(pending));
        when(artworks.findById(artworkId)).thenReturn(Optional.of(artwork));
        when(artworks.save(any(Artwork.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(changes.save(any(SensitiveArtworkChange.class))).thenAnswer(invocation -> invocation.getArgument(0));

        SensitiveArtworkChange approved = service.decide(pending.getId(), true, "Evidence accepted.");

        assertThat(approved.getStatus()).isEqualTo(SensitiveChangeStatus.APPROVED);
        assertThat(approved.getReviewerId()).isEqualTo(reviewerId);
        assertThat(artwork.getOwnershipDetails()).isEqualTo("Transferred to my studio");
        verify(auditTrail).record(reviewerId, "SENSITIVE_ARTWORK_CHANGE_APPROVED", "SENSITIVE_ARTWORK_CHANGE",
                pending.getId().toString(), "PENDING", "APPROVED", "Evidence accepted.");
    }

    @Test
    void rejectionDoesNotApplyRequestedAuthenticityChange() {
        Artwork artwork = artwork();
        SensitiveArtworkChange pending = new SensitiveArtworkChange(UUID.randomUUID(), artworkId, ownerId,
                SensitiveChangeType.AUTHENTICITY, "true", "evidence:certificate-2");
        UUID reviewerId = UUID.randomUUID();
        asAdmin(reviewerId);
        when(changes.findById(pending.getId())).thenReturn(Optional.of(pending));
        when(changes.save(any(SensitiveArtworkChange.class))).thenAnswer(invocation -> invocation.getArgument(0));

        SensitiveArtworkChange rejected = service.decide(pending.getId(), false, "Insufficient evidence.");

        assertThat(rejected.getStatus()).isEqualTo(SensitiveChangeStatus.REJECTED);
        assertThat(artwork.isAuthenticityConfirmed()).isFalse();
        verify(artworks, never()).save(any(Artwork.class));
    }

    @Test
    void invalidImageUrlIsRejectedBeforeCreatingARequest() {
        asArtist(ownerId);
        when(artworks.findById(artworkId)).thenReturn(Optional.of(artwork()));

        assertThatThrownBy(() -> service.request(artworkId, new SensitiveArtworkChangeRequest(
                SensitiveChangeType.PRIMARY_IMAGE, "ftp://images.example/art.jpg", "evidence:image-1")))
                .isInstanceOf(DomainException.class)
                .satisfies(error -> assertThat(((DomainException) error).getCode()).isEqualTo("INVALID_IMAGE_REFERENCE"));
        verify(changes, never()).save(any(SensitiveArtworkChange.class));
    }

    private Artwork artwork() {
        return Artwork.createDraft(artworkId, ownerId, "Artist", "Title", "Oil", "10 x 10 cm",
                2020, LocalDate.of(2020, 1, 1), new BigDecimal("100"), null, null, "/image.jpg", false, Set.of());
    }

    private void asArtist(UUID id) {
        when(currentUser.requireCurrentUser()).thenReturn(new AuthenticatedUserSummary(
                id, "artist@example.com", true, true, "ACTIVE", Set.of("ARTIST")));
    }

    private void asAdmin(UUID id) {
        when(currentUser.requireCurrentUser()).thenReturn(new AuthenticatedUserSummary(
                id, "admin@example.com", true, true, "ACTIVE", Set.of("ADMIN")));
    }
}

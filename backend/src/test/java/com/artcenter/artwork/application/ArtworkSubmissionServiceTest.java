package com.artcenter.artwork.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.auction.application.AuctionService;
import com.artcenter.artwork.api.CreateArtworkSubmissionRequest;
import com.artcenter.artwork.domain.*;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.artwork.infrastructure.ArtworkSubmissionRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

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
class ArtworkSubmissionServiceTest {
    private final UUID ownerId = UUID.randomUUID();
    private final UUID artworkId = UUID.randomUUID();
    @Mock private ArtworkRepository artworks;
    @Mock private ArtworkSubmissionRepository submissions;
    @Mock private CurrentUserPort currentUser;
    @Mock private AuditTrailPort auditTrail;
    @Mock private AuctionService auctionService;
    private ArtworkSubmissionService service;

    @BeforeEach
    void setUp() { service = new ArtworkSubmissionService(artworks, submissions, currentUser, auditTrail, auctionService); }

    @Test
    void eligibleOwnerCreatesPendingSubmissionWithoutChangingPublication() {
        Artwork artwork = artwork();
        asArtist(ownerId);
        when(artworks.findById(artworkId)).thenReturn(Optional.of(artwork));
        when(submissions.save(any(ArtworkSubmission.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ArtworkSubmission submission = service.submit(artworkId, new CreateArtworkSubmissionRequest(
                ArtworkSubmissionType.CURATED_EXHIBITION, UUID.randomUUID().toString(), "Ready for the spring exhibition."));

        assertThat(submission.getStatus()).isEqualTo(ArtworkReviewStatus.PENDING);
        assertThat(submission.getOwnerId()).isEqualTo(ownerId);
        assertThat(UUID.fromString(submission.getTargetReference())).isNotNull();
        assertThat(artwork.getLifecycleState()).isEqualTo(LifecycleState.PUBLISHED);
        assertThat(artwork.getVisibility()).isEqualTo(Visibility.PUBLIC);
    }

    @Test
    void anotherArtistCannotSubmitTheArtwork() {
        Artwork artwork = artwork();
        asArtist(UUID.randomUUID());
        when(artworks.findById(artworkId)).thenReturn(Optional.of(artwork));

        assertThatThrownBy(() -> service.submit(artworkId, new CreateArtworkSubmissionRequest(
                ArtworkSubmissionType.AUCTION, "auction-call-9", "Submission details.")))
                .isInstanceOf(DomainException.class)
                .satisfies(error -> assertThat(((DomainException) error).getCode()).isEqualTo("ARTWORK_FORBIDDEN"));
        verify(submissions, never()).save(any(ArtworkSubmission.class));
    }

    @Test
    void adminDecisionIsRecordedSeparatelyFromPortfolioPublication() {
        ArtworkSubmission submission = new ArtworkSubmission(UUID.randomUUID(), artworkId, ownerId,
                ArtworkSubmissionType.AUCTION, "auction-call-9", "Submission details.");
        UUID reviewerId = UUID.randomUUID();
        when(currentUser.requireCurrentUser()).thenReturn(new AuthenticatedUserSummary(
                reviewerId, "admin@example.com", true, true, "ACTIVE", Set.of("ADMIN")));
        when(submissions.findById(submission.getId())).thenReturn(Optional.of(submission));
        when(submissions.save(any(ArtworkSubmission.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ArtworkSubmission approved = service.decide(submission.getId(), true, "Approved for review.");

        assertThat(approved.getStatus()).isEqualTo(ArtworkReviewStatus.APPROVED);
        assertThat(approved.getReviewerId()).isEqualTo(reviewerId);
        assertThat(approved.getDecidedAt()).isNotNull();
        verify(auditTrail).record(reviewerId, "ARTWORK_SUBMISSION_APPROVED", "ARTWORK_SUBMISSION",
                submission.getId().toString(), "PENDING", "APPROVED", "Approved for review.");
    }

    private Artwork artwork() {
        Artwork artwork = Artwork.createDraft(artworkId, ownerId, "Artist", "Title", "Oil", "10 x 10 cm",
                2020, LocalDate.of(2020, 1, 1), new BigDecimal("100"), null, null, "/image.jpg", false, Set.of());
        ReflectionTestUtils.setField(artwork, "lifecycleState", LifecycleState.PUBLISHED);
        ReflectionTestUtils.setField(artwork, "visibility", Visibility.PUBLIC);
        return artwork;
    }

    private void asArtist(UUID id) {
        when(currentUser.requireCurrentUser()).thenReturn(new AuthenticatedUserSummary(
                id, "artist@example.com", true, true, "ACTIVE", Set.of("ARTIST")));
    }
}

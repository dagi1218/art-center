package com.artcenter.exhibition.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.artwork.application.ExhibitionArtworkPort;
import com.artcenter.common.exception.DomainException;
import com.artcenter.exhibition.api.ExhibitionLifecycleRequest;
import com.artcenter.exhibition.api.ExhibitionResponse;
import com.artcenter.exhibition.api.ExhibitionSubmissionRequest;
import com.artcenter.identity.application.ActiveArtistPort;
import com.artcenter.identity.application.ActiveCuratorPort;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import com.artcenter.identity.application.InstitutionExhibitionAuthorization;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExhibitionServiceWorkflowTest {
    @Mock private JdbcTemplate jdbc;
    @Mock private CurrentUserPort users;
    @Mock private InstitutionExhibitionAuthorization institutionAuthorization;
    @Mock private AuditTrailPort audit;
    @Mock private ActiveArtistPort activeArtists;
    @Mock private ActiveCuratorPort activeCurators;
    @Mock private ExhibitionArtworkPort eligibleArtwork;

    private ExhibitionService service;
    private final UUID curatorId = UUID.randomUUID();
    private final UUID artistId = UUID.randomUUID();
    private final UUID exhibitionId = UUID.randomUUID();
    private final UUID artworkId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new ExhibitionService(jdbc, users, institutionAuthorization, audit,
                activeArtists, activeCurators, eligibleArtwork);
    }

    @Test
    void curatorCanMoveDraftToReviewAndTheTransitionIsAudited() {
        when(users.requireCurrentUser()).thenReturn(user(curatorId, "CURATOR"));
        stubExhibition(exhibition("PRIVATE", "DRAFT", curatorId, true));

        service.transition(exhibitionId, new ExhibitionLifecycleRequest("UNDER_REVIEW", "Ready for review"));

        verify(jdbc).update(contains("UPDATE exhibitions SET status"), any(Object[].class));
        verify(jdbc).update(contains("INSERT INTO exhibition_history"), any(Object[].class));
        verify(audit).record(curatorId, "EXHIBITION_LIFECYCLE_CHANGED", "exhibition", exhibitionId.toString(),
                "DRAFT", "UNDER_REVIEW", "Ready for review");
    }

    @Test
    void blockedLifecycleTransitionDoesNotWriteHistoryOrUpdate() {
        when(users.requireCurrentUser()).thenReturn(user(curatorId, "CURATOR"));
        stubExhibition(exhibition("PUBLIC", "DRAFT", curatorId, true));

        assertThatThrownBy(() -> service.transition(exhibitionId,
                new ExhibitionLifecycleRequest("ACTIVE", "skip review")))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("transition is not permitted");

        verify(jdbc, never()).update(contains("UPDATE exhibitions"), any(Object[].class));
        verify(jdbc, never()).update(contains("INSERT INTO exhibition_history"), any(Object[].class));
    }

    @ParameterizedTest
    @CsvSource({
            "DRAFT, UNDER_REVIEW", "DRAFT, CANCELLED",
            "UNDER_REVIEW, UPCOMING", "UNDER_REVIEW, REJECTED", "UNDER_REVIEW, CANCELLED",
            "UPCOMING, ACTIVE", "UPCOMING, CANCELLED",
            "ACTIVE, CLOSED", "ACTIVE, CANCELLED",
            "CLOSED, ARCHIVED", "REJECTED, ARCHIVED", "CANCELLED, ARCHIVED"
    })
    void lifecycleStateTransitionsFollowTheCompleteAllowedMatrix(String current, String next) {
        when(users.requireCurrentUser()).thenReturn(user(curatorId, "CURATOR"));
        stubExhibition(exhibition("PUBLIC", current, curatorId, false));

        service.transition(exhibitionId, new ExhibitionLifecycleRequest(next, "matrix case"));

        verify(jdbc).update(contains("UPDATE exhibitions SET status"), any(Object[].class));
    }

    @Test
    void privateExhibitionCannotBeFetchedByAVisitorWhileUnlistedDirectAccessWorks() {
        when(users.findCurrentUser()).thenReturn(Optional.empty());
        stubExhibition(exhibition("PRIVATE", "ACTIVE", curatorId, false));
        assertThatThrownBy(() -> service.get(exhibitionId))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("Exhibition was not found");

        stubExhibition(exhibition("UNLISTED", "ACTIVE", curatorId, false));
        service.get(exhibitionId);
    }

    @Test
    void publicDiscoveryQueryExcludesUnlistedAndPrivateExhibitions() {
        when(jdbc.queryForObject(contains("visibility = 'PUBLIC'"), eq(Long.class))).thenReturn(0L);
        doReturn(List.of()).when(jdbc).query(contains("SELECT * FROM exhibitions"), any(RowMapper.class),
                eq(20), eq(0L));

        service.browse(0, 20);

        verify(jdbc).queryForObject(contains("visibility = 'PUBLIC'"), eq(Long.class));
    }

    @Test
    void accessibleExhibitionListsOnlyAcceptedArtworksInSlotOrder() {
        ExhibitionResponse publicExhibition = exhibition("PUBLIC", "ACTIVE", curatorId, false);
        doReturn(List.of(publicExhibition)).when(jdbc).query(contains("SELECT * FROM exhibitions"),
                any(RowMapper.class), eq(exhibitionId));
        doReturn(List.of(artworkId)).when(jdbc).query(contains("SELECT artwork_id"),
                any(RowMapper.class), eq(exhibitionId));

        var artworkIds = service.participatingArtworkIds(exhibitionId);

        org.assertj.core.api.Assertions.assertThat(artworkIds).containsExactly(artworkId);
        verify(jdbc).query(contains("status = 'ACCEPTED'"), any(RowMapper.class), eq(exhibitionId));
    }

    @Test
    void organizerCanChangeVisibilityAndTheChangeIsRecorded() {
        when(users.requireCurrentUser()).thenReturn(user(curatorId, "CURATOR"));
        stubExhibition(exhibition("UNLISTED", "ACTIVE", curatorId, false));

        service.setVisibility(exhibitionId, "PRIVATE");

        verify(jdbc).update(contains("UPDATE exhibitions SET visibility"), any(Object[].class));
        verify(jdbc).update(contains("INSERT INTO exhibition_history"), any(Object[].class));
        verify(audit).record(curatorId, "EXHIBITION_VISIBILITY_CHANGED", "exhibition", exhibitionId.toString(),
                "UNLISTED", "PRIVATE", "Organizer changed exhibition visibility.");
    }

    @Test
    void invitationRequiresAnActiveArtistAndRecordsInvitation() {
        when(users.requireCurrentUser()).thenReturn(user(curatorId, "CURATOR"));
        stubExhibition(exhibition("PRIVATE", "DRAFT", curatorId, false));
        when(activeArtists.isActiveArtist(artistId)).thenReturn(true);

        service.invite(exhibitionId, artistId);

        verify(jdbc).update(contains("INSERT INTO exhibition_invitations"), any(Object[].class));
    }

    @Test
    void openCallArtistSubmissionChecksArtworkOwnershipAndQueuesSelection() {
        when(users.requireCurrentUser()).thenReturn(user(artistId, "ARTIST"));
        when(users.findCurrentUser()).thenReturn(Optional.of(user(artistId, "ARTIST")));
        stubExhibition(exhibition("PUBLIC", "ACTIVE", curatorId, true));
        when(jdbc.queryForObject(contains("exhibition_invitations"), eq(Boolean.class), eq(exhibitionId), eq(artistId)))
                .thenReturn(false);

        service.submit(exhibitionId, new ExhibitionSubmissionRequest(artworkId, "Consider for east wall"));

        verify(eligibleArtwork).requireOwnedEligibleArtwork(artworkId, artistId);
        verify(jdbc).update(contains("INSERT INTO exhibition_submissions"), any(Object[].class));
        verify(jdbc).update(contains("INSERT INTO exhibition_history"), any(Object[].class));
    }

    @Test
    void nonCuratorCannotChangeExhibitionLifecycle() {
        when(users.requireCurrentUser()).thenReturn(user(artistId, "ARTIST"));
        stubExhibition(exhibition("PUBLIC", "DRAFT", curatorId, false));

        assertThatThrownBy(() -> service.transition(exhibitionId,
                new ExhibitionLifecycleRequest("UNDER_REVIEW", "try")))
                .isInstanceOf(DomainException.class);

        verify(jdbc, never()).update(contains("UPDATE exhibitions"), any(Object[].class));
    }

    private void stubExhibition(ExhibitionResponse exhibition) {
        doReturn(List.of(exhibition)).when(jdbc).query(anyString(), any(RowMapper.class), any(UUID.class));
    }

    private ExhibitionResponse exhibition(String visibility, String status, UUID curator, boolean openCall) {
        return new ExhibitionResponse(exhibitionId, "Show", "A group show", "2D", "CURATOR", curator,
                curator, curator, visibility, status, null, null, openCall, Instant.now(), Instant.now());
    }

    private AuthenticatedUserSummary user(UUID id, String role) {
        return new AuthenticatedUserSummary(id, "user@example.com", true, true, "ACTIVE", Set.of(role));
    }
}

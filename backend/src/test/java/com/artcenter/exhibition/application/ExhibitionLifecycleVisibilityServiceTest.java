package com.artcenter.exhibition.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.artwork.application.ExhibitionArtworkPort;
import com.artcenter.common.exception.DomainException;
import com.artcenter.exhibition.api.ExhibitionLifecycleRequest;
import com.artcenter.exhibition.api.ExhibitionPageResponse;
import com.artcenter.exhibition.api.ExhibitionResponse;
import com.artcenter.identity.application.ActiveArtistPort;
import com.artcenter.identity.application.ActiveCuratorPort;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import com.artcenter.identity.application.InstitutionExhibitionAuthorization;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExhibitionLifecycleVisibilityServiceTest {

    @Mock
    private JdbcTemplate jdbc;

    @Mock
    private CurrentUserPort users;

    @Mock
    private InstitutionExhibitionAuthorization institutionAuthorization;

    @Mock
    private AuditTrailPort audit;

    @Mock
    private ActiveArtistPort activeArtists;

    @Mock
    private ActiveCuratorPort activeCurators;

    @Mock
    private ExhibitionArtworkPort eligibleArtwork;

    private ExhibitionService service;

    @BeforeEach
    void setUp() {
        service = new ExhibitionService(jdbc, users, institutionAuthorization, audit,
                activeArtists, activeCurators, eligibleArtwork);
    }

    @Test
    void unlistedPublishedExhibitionCanBeOpenedDirectly() {
        UUID exhibitionId = UUID.randomUUID();
        ExhibitionResponse unlisted = exhibition(exhibitionId, "UNLISTED", "UPCOMING");
        when(users.findCurrentUser()).thenReturn(Optional.empty());
        stubExhibition(unlisted);

        assertThat(service.get(exhibitionId)).isEqualTo(unlisted);
    }

    @Test
    void privateExhibitionIsHiddenFromNonManagers() {
        UUID exhibitionId = UUID.randomUUID();
        ExhibitionResponse privateExhibition = exhibition(exhibitionId, "PRIVATE", "UPCOMING");
        when(users.findCurrentUser()).thenReturn(Optional.empty());
        stubExhibition(privateExhibition);

        assertThatThrownBy(() -> service.get(exhibitionId))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("Exhibition was not found");
    }

    @Test
    void browseRestrictsDiscoveryToPublicPublishedExhibitions() {
        UUID exhibitionId = UUID.randomUUID();
        ExhibitionResponse publicExhibition = exhibition(exhibitionId, "PUBLIC", "UPCOMING");
        when(jdbc.queryForObject(anyString(), eq(Long.class))).thenReturn(1L);
        doReturn(List.of(publicExhibition)).when(jdbc)
                .query(argThat(sql -> sql.contains("visibility = 'PUBLIC'")
                                && sql.contains("status IN ('UPCOMING', 'ACTIVE', 'CLOSED')")),
                        any(RowMapper.class), any(Integer.class), any(Long.class));

        ExhibitionPageResponse page = service.browse(0, 20);

        assertThat(page.items()).containsExactly(publicExhibition);
        assertThat(page.totalElements()).isEqualTo(1);
        verify(jdbc).queryForObject(
                argThat(sql -> sql.contains("visibility = 'PUBLIC'")
                        && sql.contains("status IN ('UPCOMING', 'ACTIVE', 'CLOSED')")),
                eq(Long.class));
    }

    @Test
    void invalidLifecycleTransitionIsRejectedWithoutChangingState() {
        UUID exhibitionId = UUID.randomUUID();
        ExhibitionResponse draft = exhibition(exhibitionId, "PUBLIC", "DRAFT");
        AuthenticatedUserSummary curator = new AuthenticatedUserSummary(
                draft.assignedCuratorId(), "curator@example.com", true, true, "ACTIVE", Set.of("CURATOR"));
        when(users.requireCurrentUser()).thenReturn(curator);
        stubExhibition(draft);

        assertThatThrownBy(() -> service.transition(exhibitionId,
                new ExhibitionLifecycleRequest("ACTIVE", "Skip review")))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("transition is not permitted");

        verify(jdbc, never()).update(contains("UPDATE exhibitions SET status"), any(Object[].class));
        verify(audit, never()).record(eq(curator.id()), eq("EXHIBITION_LIFECYCLE_CHANGED"),
                anyString(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void permittedLifecycleTransitionIsAuditedAndRecorded() {
        UUID exhibitionId = UUID.randomUUID();
        ExhibitionResponse draft = exhibition(exhibitionId, "PUBLIC", "DRAFT");
        AuthenticatedUserSummary curator = new AuthenticatedUserSummary(
                draft.assignedCuratorId(), "curator@example.com", true, true, "ACTIVE", Set.of("CURATOR"));
        when(users.requireCurrentUser()).thenReturn(curator);
        stubExhibition(draft);

        service.transition(exhibitionId, new ExhibitionLifecycleRequest("UNDER_REVIEW", "Ready for review"));

        verify(jdbc).update(contains("UPDATE exhibitions SET status"), any(Object[].class));
        verify(jdbc).update(contains("INSERT INTO exhibition_history"), any(Object[].class));
        verify(audit).record(curator.id(), "EXHIBITION_LIFECYCLE_CHANGED", "exhibition",
                exhibitionId.toString(), "DRAFT", "UNDER_REVIEW", "Ready for review");
    }

    private ExhibitionResponse exhibition(UUID id, String visibility, String status) {
        UUID curatorId = UUID.randomUUID();
        return new ExhibitionResponse(id, "Regional Voices", "A group exhibition.", "PHYSICAL",
                "CURATOR", curatorId, curatorId, curatorId, visibility, status,
                null, null, false, Instant.now(), Instant.now());
    }

    private void stubExhibition(ExhibitionResponse exhibition) {
        doReturn(List.of(exhibition)).when(jdbc).query(anyString(), any(RowMapper.class), any(UUID.class));
    }
}

package com.artcenter.exhibition.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.artwork.application.ExhibitionArtworkPort;
import com.artcenter.common.exception.DomainException;
import com.artcenter.exhibition.api.ExhibitionDecisionRequest;
import com.artcenter.exhibition.api.ExhibitionRequest;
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
import org.springframework.jdbc.core.ResultSetExtractor;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExhibitionSelectionServiceTest {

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
    void institutionExhibitionRequiresAnAssignedCurator() {
        AuthenticatedUserSummary representative = user(Set.of("INSTITUTION_REP"));
        when(users.requireCurrentUser()).thenReturn(representative);
        UUID institutionId = UUID.randomUUID();

        assertThatThrownBy(() -> service.create(institutionRequest(institutionId, null)))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("must have an assigned curator");

        verify(institutionAuthorization).requireCanOrganizeExhibition(institutionId, representative.id());
        verifyNoInteractions(activeCurators, audit);
        verify(jdbc, never()).update(contains("INSERT INTO exhibitions"), any(Object[].class));
    }

    @Test
    void institutionExhibitionRejectsInactiveAssignedCurator() {
        AuthenticatedUserSummary representative = user(Set.of("INSTITUTION_REP"));
        when(users.requireCurrentUser()).thenReturn(representative);
        UUID assignedCuratorId = UUID.randomUUID();
        when(activeCurators.isActiveCurator(assignedCuratorId)).thenReturn(false);

        assertThatThrownBy(() -> service.create(institutionRequest(UUID.randomUUID(), assignedCuratorId)))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("active curator authorization");

        verifyNoInteractions(audit);
        verify(jdbc, never()).update(contains("INSERT INTO exhibitions"), any(Object[].class));
    }

    @Test
    void authorizedInstitutionRepresentativeCreatesExhibitionWithActiveAssignedCurator() {
        AuthenticatedUserSummary representative = user(Set.of("INSTITUTION_REP"));
        when(users.requireCurrentUser()).thenReturn(representative);
        UUID institutionId = UUID.randomUUID();
        UUID assignedCuratorId = UUID.randomUUID();
        when(activeCurators.isActiveCurator(assignedCuratorId)).thenReturn(true);
        UUID exhibitionId = UUID.randomUUID();
        ExhibitionResponse created = new ExhibitionResponse(exhibitionId, "Regional Voices",
                "A group exhibition.", "PHYSICAL", "INSTITUTION", institutionId, representative.id(),
                assignedCuratorId, "PRIVATE", "DRAFT", null, null, false, Instant.now(), Instant.now());
        doReturn(List.of(created)).when(jdbc).query(anyString(), any(RowMapper.class), any(UUID.class));

        ExhibitionResponse response = service.create(institutionRequest(institutionId, assignedCuratorId));

        assertThat(response.assignedCuratorId()).isEqualTo(assignedCuratorId);
        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).update(contains("INSERT INTO exhibitions"), args.capture());
        assertThat(args.getValue()[7]).isEqualTo(assignedCuratorId);
        verify(institutionAuthorization).requireCanOrganizeExhibition(institutionId, representative.id());
    }

    @Test
    void institutionRepresentativeCannotDecideForTheAssignedCurator() {
        UUID exhibitionId = UUID.randomUUID();
        UUID assignedCuratorId = UUID.randomUUID();
        AuthenticatedUserSummary representative = user(Set.of("INSTITUTION_REP"));
        when(users.requireCurrentUser()).thenReturn(representative);
        stubExhibition(exhibitionId, assignedCuratorId);

        assertThatThrownBy(() -> service.decide(exhibitionId, UUID.randomUUID(),
                new ExhibitionDecisionRequest("ACCEPTED", null, null)))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("Only the assigned active curator");

        verify(jdbc, never()).update(contains("UPDATE exhibition_submissions"), any(Object[].class));
        verifyNoInteractions(audit);
    }

    @Test
    void assignedCuratorCanRecordDecisionAndSelectionHistory() {
        UUID exhibitionId = UUID.randomUUID();
        UUID assignedCuratorId = UUID.randomUUID();
        UUID submissionId = UUID.randomUUID();
        AuthenticatedUserSummary curator = new AuthenticatedUserSummary(
                assignedCuratorId, "curator@example.com", true, true, "ACTIVE", Set.of("CURATOR"));
        when(users.requireCurrentUser()).thenReturn(curator);
        stubExhibition(exhibitionId, assignedCuratorId);
        doReturn("PENDING").when(jdbc).query(anyString(), any(ResultSetExtractor.class),
                any(UUID.class), any(UUID.class));

        service.decide(exhibitionId, submissionId, new ExhibitionDecisionRequest("ACCEPTED", 4, "Selected"));

        verify(jdbc).update(contains("UPDATE exhibition_submissions"), any(Object[].class));
        verify(jdbc).update(contains("INSERT INTO exhibition_selection_history"), any(Object[].class));
        verify(audit).record(assignedCuratorId, "EXHIBITION_SELECTION_ACCEPTED", "exhibition_submission",
                submissionId.toString(), "PENDING", "ACCEPTED", "Selected");
    }

    private ExhibitionRequest institutionRequest(UUID institutionId, UUID curatorId) {
        return new ExhibitionRequest("Regional Voices", "A group exhibition.", "PHYSICAL",
                "INSTITUTION", institutionId, curatorId, "PRIVATE", null, null, false);
    }

    private AuthenticatedUserSummary user(Set<String> roles) {
        return new AuthenticatedUserSummary(UUID.randomUUID(), "rep@example.com", true, true, "ACTIVE", roles);
    }

    private void stubExhibition(UUID exhibitionId, UUID assignedCuratorId) {
        ExhibitionResponse exhibition = new ExhibitionResponse(exhibitionId, "Regional Voices",
                "A group exhibition.", "PHYSICAL", "INSTITUTION", UUID.randomUUID(), UUID.randomUUID(),
                assignedCuratorId, "PRIVATE", "UNDER_REVIEW", null, null, false, Instant.now(), Instant.now());
        doReturn(List.of(exhibition)).when(jdbc).query(anyString(), any(RowMapper.class), any(UUID.class));
    }
}

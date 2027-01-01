package com.artcenter.exhibition.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.common.exception.DomainException;
import com.artcenter.artwork.application.ExhibitionArtworkPort;
import com.artcenter.exhibition.api.ExhibitionProposalRequest;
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

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExhibitionProposalServiceTest {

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
        service = new ExhibitionService(
                jdbc, users, institutionAuthorization, audit, activeArtists, activeCurators, eligibleArtwork);
    }

    @Test
    void artistProposalIsRecordedWithoutCreatingAnExhibition() {
        AuthenticatedUserSummary artist = user(Set.of("ARTIST"));
        when(users.requireCurrentUser()).thenReturn(artist);

        var response = service.propose(new ExhibitionProposalRequest(
                "  New Voices  ", "  A group show proposal.  ", "  PHYSICAL  ", "  Opening in June  "));

        assertThat(response.proposerId()).isEqualTo(artist.id());
        assertThat(response.title()).isEqualTo("New Voices");
        assertThat(response.description()).isEqualTo("A group show proposal.");
        assertThat(response.format()).isEqualTo("PHYSICAL");
        assertThat(response.proposedDetails()).isEqualTo("  Opening in June  ");
        assertThat(response.status()).isEqualTo("SUBMITTED");
        verify(jdbc).update(contains("INSERT INTO exhibition_proposals"), any(Object[].class));
        verify(jdbc, never()).update(contains("INSERT INTO exhibitions"), any(Object[].class));
    }

    @Test
    void nonArtistCannotSubmitAProposal() {
        when(users.requireCurrentUser()).thenReturn(user(Set.of("BUYER")));

        assertThatThrownBy(() -> service.propose(new ExhibitionProposalRequest(
                "New Voices", "A group show proposal.", "PHYSICAL", null)))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("Only an authenticated artist");

        verifyNoInteractions(jdbc, audit);
    }

    @Test
    void nonCuratorCannotCreateAnExhibition() {
        AuthenticatedUserSummary artist = user(Set.of("ARTIST"));
        when(users.requireCurrentUser()).thenReturn(artist);

        assertThatThrownBy(() -> service.create(new ExhibitionRequest(
                "New Voices", "A group show.", "PHYSICAL", "CURATOR", artist.id(), null,
                "PRIVATE", null, null, false)))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("active curator");

        verifyNoInteractions(jdbc, institutionAuthorization, audit);
    }

    @Test
    void curatorCreationStartsAsDraftAndUsesTheCuratorAsOrganizer() {
        AuthenticatedUserSummary curator = user(Set.of("CURATOR"));
        when(users.requireCurrentUser()).thenReturn(curator);
        UUID exhibitionId = UUID.randomUUID();
        ExhibitionResponse created = new ExhibitionResponse(exhibitionId, "New Voices", "A group show.",
                "3D", "CURATOR", curator.id(), curator.id(), curator.id(), "PUBLIC", "DRAFT",
                null, null, false, Instant.now(), Instant.now());
        doReturn(List.of(created)).when(jdbc)
                .query(any(String.class), any(RowMapper.class), any(UUID.class));

        ExhibitionResponse response = service.create(new ExhibitionRequest(
                "New Voices", "A group show.", "3D", "CURATOR", curator.id(), curator.id(),
                "PUBLIC", null, null, false));

        assertThat(response.status()).isEqualTo("DRAFT");
        assertThat(response.format()).isEqualTo("3D");
        assertThat(response.organizerId()).isEqualTo(curator.id());
        verify(jdbc).update(contains("INSERT INTO exhibitions"), any(Object[].class));
        verify(institutionAuthorization, never()).requireCanOrganizeExhibition(any(), any());
    }

    private AuthenticatedUserSummary user(Set<String> roles) {
        return new AuthenticatedUserSummary(UUID.randomUUID(), "user@example.com", true, true, "ACTIVE", roles);
    }
}

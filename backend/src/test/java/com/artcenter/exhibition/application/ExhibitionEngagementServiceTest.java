package com.artcenter.exhibition.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.artwork.application.ExhibitionArtworkPort;
import com.artcenter.common.exception.DomainException;
import com.artcenter.exhibition.api.ExhibitionResponse;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.ActiveArtistPort;
import com.artcenter.identity.application.ActiveCuratorPort;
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
class ExhibitionEngagementServiceTest {
    @Mock private JdbcTemplate jdbc;
    @Mock private CurrentUserPort users;
    @Mock private InstitutionExhibitionAuthorization institutionAuthorization;
    @Mock private AuditTrailPort audit;
    @Mock private ActiveArtistPort activeArtists;
    @Mock private ActiveCuratorPort activeCurators;
    @Mock private ExhibitionArtworkPort eligibleArtwork;

    private ExhibitionService service;
    private final UUID visitorId = UUID.randomUUID();
    private final UUID exhibitionId = UUID.randomUUID();
    private final UUID artworkId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new ExhibitionService(jdbc, users, institutionAuthorization, audit,
                activeArtists, activeCurators, eligibleArtwork);
        when(users.requireCurrentUser()).thenReturn(new AuthenticatedUserSummary(
                visitorId, "visitor@example.com", true, true, "ACTIVE", Set.of("BUYER")));
    }

    @Test
    void favoriteCanBeRepeatedAndUsesOnlyFavoriteEngagementStorage() {
        stubExhibition("PUBLIC", "ACTIVE");

        service.favorite(exhibitionId);
        service.favorite(exhibitionId);

        verify(jdbc, org.mockito.Mockito.times(2)).update(contains("INSERT INTO exhibition_favorites"),
                any(Object[].class));
        verify(jdbc, never()).update(contains("reservation"), any(Object[].class));
    }

    @Test
    void privateExhibitionCannotBeFavoritedByVisitor() {
        stubExhibition("PRIVATE", "ACTIVE");

        assertThatThrownBy(() -> service.favorite(exhibitionId))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("Exhibition was not found");

        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void purchaseInterestRequiresAcceptedArtworkAndCreatesNoCommercialRecord() {
        stubExhibition("PUBLIC", "ACTIVE");
        when(jdbc.queryForObject(contains("status = 'ACCEPTED'"), eq(Boolean.class), eq(exhibitionId), eq(artworkId)))
                .thenReturn(true);

        service.expressPurchaseInterest(exhibitionId, artworkId);

        verify(jdbc).update(contains("INSERT INTO exhibition_purchase_interests"), any(Object[].class));
        verify(jdbc, never()).update(contains("artwork_reservations"), any(Object[].class));
        verify(jdbc, never()).update(contains("commercial_transactions"), any(Object[].class));
    }

    @Test
    void purchaseInterestRejectsArtworkOutsideTheExhibition() {
        stubExhibition("PUBLIC", "ACTIVE");
        when(jdbc.queryForObject(contains("status = 'ACCEPTED'"), eq(Boolean.class), eq(exhibitionId), eq(artworkId)))
                .thenReturn(false);

        assertThatThrownBy(() -> service.expressPurchaseInterest(exhibitionId, artworkId))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("not participating");

        verify(jdbc, never()).update(contains("INSERT INTO exhibition_purchase_interests"), any(Object[].class));
    }

    private void stubExhibition(String visibility, String status) {
        ExhibitionResponse exhibition = new ExhibitionResponse(exhibitionId, "Show", "Description", "2D",
                "CURATOR", UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), visibility, status,
                null, null, false, Instant.now(), Instant.now());
        doReturn(List.of(exhibition)).when(jdbc).query(anyString(), any(RowMapper.class), any(UUID.class));
    }
}

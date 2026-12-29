package com.artcenter.exhibition.application;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExhibitionActivityServiceTest {

    @Mock
    private NamedParameterJdbcTemplate jdbc;

    private ExhibitionActivityService service;

    @BeforeEach
    void setUp() {
        service = new ExhibitionActivityService(jdbc);
    }

    @Test
    void followedFeedQueriesOnlyPublicPublishedExhibitions() {
        UUID curatorId = UUID.randomUUID();
        UUID exhibitionId = UUID.randomUUID();
        ExhibitionActivity activity = new ExhibitionActivity(
                "EXHIBITION_UPDATED", "CURATOR", curatorId, exhibitionId,
                "Regional Voices", Instant.now());
        when(jdbc.queryForObject(any(String.class), any(SqlParameterSource.class), eq(Long.class))).thenReturn(1L);
        doReturn(List.of(activity)).when(jdbc).query(
                contains("visibility = 'PUBLIC' AND status IN ('UPCOMING', 'ACTIVE', 'CLOSED')"),
                any(SqlParameterSource.class), any(RowMapper.class));

        var page = service.findPublicActivity(Set.of(curatorId), Set.of(), PageRequest.of(0, 10));

        assertThat(page.getContent()).containsExactly(activity);
        verify(jdbc).queryForObject(
                contains("visibility = 'PUBLIC' AND status IN ('UPCOMING', 'ACTIVE', 'CLOSED')"),
                any(MapSqlParameterSource.class), eq(Long.class));
    }

    @Test
    void feedDoesNotQueryWhenNoCuratorsOrInstitutionsAreFollowed() {
        var page = service.findPublicActivity(Set.of(), Set.of(), PageRequest.of(0, 10));

        assertThat(page.getContent()).isEmpty();
        verify(jdbc, never()).queryForObject(any(String.class), any(SqlParameterSource.class), eq(Long.class));
    }
}

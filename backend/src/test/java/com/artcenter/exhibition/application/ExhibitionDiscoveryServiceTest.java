package com.artcenter.exhibition.application;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ExhibitionDiscoveryServiceTest {

    @Mock
    private JdbcTemplate jdbc;

    private ExhibitionDiscoveryService service;

    @BeforeEach
    void setUp() {
        service = new ExhibitionDiscoveryService(jdbc);
    }

    @Test
    void searchIncludesOnlyPublicUpcomingActiveAndClosedExhibitions() {
        UUID exhibitionId = UUID.randomUUID();
        Instant now = Instant.now();
        ExhibitionSearchResult result = new ExhibitionSearchResult(
                exhibitionId, "Regional Voices", "A group show.", "PHYSICAL", now, now);
        when(jdbc.queryForObject(anyString(), eq(Long.class), anyString(), anyString(), anyString())).thenReturn(1L);
        doReturn(List.of(result)).when(jdbc).query(
                argThat(sql -> sql.contains("visibility = 'PUBLIC'")
                        && sql.contains("status IN ('UPCOMING', 'ACTIVE', 'CLOSED')")),
                any(RowMapper.class), anyString(), anyString(), anyString(), any(Integer.class), any(Long.class));

        var page = service.searchPublic("regional", "NEWEST", PageRequest.of(0, 10));

        assertThat(page.getContent()).containsExactly(result);
        assertThat(page.getTotalElements()).isEqualTo(1);
        verify(jdbc).queryForObject(
                argThat(sql -> sql.contains("visibility = 'PUBLIC'")
                        && sql.contains("status IN ('UPCOMING', 'ACTIVE', 'CLOSED')")),
                eq(Long.class), eq("%regional%"), eq("%regional%"), eq("%regional%"));
    }
}

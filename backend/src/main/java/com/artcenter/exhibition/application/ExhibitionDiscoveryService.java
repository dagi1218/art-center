package com.artcenter.exhibition.application;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class ExhibitionDiscoveryService implements ExhibitionDiscoveryPort {

    private final JdbcTemplate jdbc;

    public ExhibitionDiscoveryService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ExhibitionSearchResult> searchPublic(String query, String sort, Pageable pageable) {
        String order = "OLDEST".equals(sort) ? "created_at ASC" : "updated_at DESC";
        String term = query == null ? "" : query;
        String pattern = "%" + term.toLowerCase(Locale.ROOT) + "%";

        Long total = jdbc.queryForObject("""
                SELECT COUNT(*)
                FROM exhibitions
                WHERE visibility = 'PUBLIC'
                  AND status IN ('UPCOMING', 'ACTIVE', 'CLOSED')
                  AND (LOWER(title) LIKE ?
                       OR LOWER(description) LIKE ?
                       OR LOWER(format) LIKE ?)
                """,
                Long.class,
                pattern, pattern, pattern);

        List<ExhibitionSearchResult> items = jdbc.query("""
                SELECT id, title, description, format, created_at, updated_at
                FROM exhibitions
                WHERE visibility = 'PUBLIC'
                  AND status IN ('UPCOMING', 'ACTIVE', 'CLOSED')
                  AND (LOWER(title) LIKE ?
                       OR LOWER(description) LIKE ?
                       OR LOWER(format) LIKE ?)
                ORDER BY\s""" + order + ", id ASC LIMIT ? OFFSET ?",
                (rs, row) -> new ExhibitionSearchResult(
                        rs.getObject("id", UUID.class),
                        rs.getString("title"),
                        rs.getString("description"),
                        rs.getString("format"),
                        rs.getTimestamp("created_at").toInstant(),
                        rs.getTimestamp("updated_at").toInstant()),
                pattern, pattern, pattern,
                pageable.getPageSize(), pageable.getOffset());

        return new PageImpl<>(items, pageable, total == null ? 0 : total);
    }
}
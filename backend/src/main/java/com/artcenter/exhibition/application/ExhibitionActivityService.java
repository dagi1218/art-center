package com.artcenter.exhibition.application;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class ExhibitionActivityService implements ExhibitionActivityPort {
    private final NamedParameterJdbcTemplate jdbc;

    public ExhibitionActivityService(NamedParameterJdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    @Transactional(readOnly = true)
    public Page<ExhibitionActivity> findPublicActivity(Set<UUID> followedCuratorIds,
                                                       Set<UUID> followedInstitutionIds,
                                                       Pageable pageable) {
        if (followedCuratorIds.isEmpty() && followedInstitutionIds.isEmpty()) {
            return Page.empty(pageable);
        }
        List<String> predicates = new ArrayList<>();
        MapSqlParameterSource args = new MapSqlParameterSource()
                .addValue("curators", followedCuratorIds)
                .addValue("institutions", followedInstitutionIds)
                .addValue("limit", pageable.getPageSize())
                .addValue("offset", pageable.getOffset());
        if (!followedCuratorIds.isEmpty()) predicates.add("(organizer_type = 'CURATOR' AND organizer_id IN (:curators))");
        if (!followedInstitutionIds.isEmpty()) predicates.add("(organizer_type = 'INSTITUTION' AND organizer_id IN (:institutions))");
        String where = "visibility = 'PUBLIC' AND status IN ('UPCOMING', 'ACTIVE', 'CLOSED') AND ("
                + String.join(" OR ", predicates) + ")";
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM exhibitions WHERE " + where, args, Long.class);
        List<ExhibitionActivity> items = jdbc.query("""
                SELECT id, organizer_type, organizer_id, title, updated_at FROM exhibitions WHERE """ + where
                + " ORDER BY updated_at DESC, id ASC LIMIT :limit OFFSET :offset",
                args, (rs, row) -> new ExhibitionActivity("EXHIBITION_UPDATED", rs.getString("organizer_type"),
                        rs.getObject("organizer_id", UUID.class), rs.getObject("id", UUID.class),
                        rs.getString("title"), rs.getTimestamp("updated_at").toInstant()));
        return new PageImpl<>(items, pageable, total == null ? 0 : total);
    }
}

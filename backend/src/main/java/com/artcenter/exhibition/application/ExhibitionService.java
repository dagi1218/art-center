package com.artcenter.exhibition.application;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.common.exception.DomainException;
import com.artcenter.exhibition.api.*;
import com.artcenter.identity.application.AuthenticatedUserSummary;
import com.artcenter.identity.application.CurrentUserPort;
import com.artcenter.identity.application.InstitutionExhibitionAuthorization;
import com.artcenter.identity.application.ActiveArtistPort;
import com.artcenter.identity.application.ActiveCuratorPort;
import com.artcenter.artwork.application.ExhibitionArtworkPort;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class ExhibitionService {
    private final JdbcTemplate jdbc;
    private final CurrentUserPort users;
    private final InstitutionExhibitionAuthorization institutionAuthorization;
    private final AuditTrailPort audit;
    private final ActiveArtistPort activeArtists;
    private final ActiveCuratorPort activeCurators;
    private final ExhibitionArtworkPort eligibleArtwork;

    public ExhibitionService(JdbcTemplate jdbc, CurrentUserPort users,
                             InstitutionExhibitionAuthorization institutionAuthorization,
                             AuditTrailPort audit, ActiveArtistPort activeArtists, ActiveCuratorPort activeCurators,
                             ExhibitionArtworkPort eligibleArtwork) {
        this.jdbc = jdbc;
        this.users = users;
        this.institutionAuthorization = institutionAuthorization;
        this.audit = audit;
        this.activeArtists = activeArtists;
        this.activeCurators = activeCurators;
        this.eligibleArtwork = eligibleArtwork;
    }

    @Transactional
    public ExhibitionProposalResponse propose(ExhibitionProposalRequest request) {
        AuthenticatedUserSummary actor = users.requireCurrentUser();
        if (!actor.hasRole("ARTIST")) {
            throw forbidden("Only an authenticated artist can submit an exhibition proposal.");
        }
        UUID id = UUID.randomUUID();
        Instant created = Instant.now();
        jdbc.update("""
                INSERT INTO exhibition_proposals (id, proposer_id, title, description, format, proposed_details)
                VALUES (?, ?, ?, ?, ?, ?)
                """, id, actor.id(), request.title().trim(), request.description().trim(),
                request.format().trim(), request.proposedDetails());
        audit.record(actor.id(), "EXHIBITION_PROPOSED", "exhibition_proposal", id.toString(), null,
                "SUBMITTED", "Artist exhibition proposal submitted; curator review required.");
        return new ExhibitionProposalResponse(id, actor.id(), request.title().trim(),
                request.description().trim(), request.format().trim(), request.proposedDetails(), "SUBMITTED", created);
    }

    @Transactional
    public ExhibitionResponse create(ExhibitionRequest request) {
        AuthenticatedUserSummary actor = users.requireCurrentUser();
        String organizerType = normalize(request.organizerType());
        String visibility = normalize(request.visibility());
        if (!"CURATOR".equals(organizerType) && !"INSTITUTION".equals(organizerType)) {
            throw bad("INVALID_ORGANIZER_TYPE", "Organizer type must be CURATOR or INSTITUTION.");
        }
        if (!"PUBLIC".equals(visibility) && !"UNLISTED".equals(visibility) && !"PRIVATE".equals(visibility)) {
            throw bad("INVALID_EXHIBITION_VISIBILITY", "Visibility must be PUBLIC, UNLISTED, or PRIVATE.");
        }
        if (request.startsAt() != null && request.endsAt() != null && !request.endsAt().isAfter(request.startsAt())) {
            throw bad("INVALID_EXHIBITION_SCHEDULE", "End time must be after start time.");
        }

        UUID organizerId = request.organizerId() == null ? actor.id() : request.organizerId();
        UUID assignedCuratorId;
        if ("CURATOR".equals(organizerType)) {
            if (!actor.hasRole("CURATOR") || !actor.id().equals(organizerId)) {
                throw forbidden("An active curator can create exhibitions only under their own organizer identity.");
            }
            if (request.assignedCuratorId() != null && !actor.id().equals(request.assignedCuratorId())) {
                throw bad("INVALID_ASSIGNED_CURATOR", "A curator-organized exhibition must be assigned to its organizer.");
            }
            assignedCuratorId = actor.id();
        } else {
            if (request.organizerId() == null) {
                throw bad("INSTITUTION_REQUIRED", "An institution ID is required for an institutional exhibition.");
            }
            organizerId = request.organizerId();
            institutionAuthorization.requireCanOrganizeExhibition(organizerId, actor.id());
            assignedCuratorId = request.assignedCuratorId();
            if (assignedCuratorId == null) {
                throw bad("ASSIGNED_CURATOR_REQUIRED", "An institutional exhibition must have an assigned curator.");
            }
            if (!activeCurators.isActiveCurator(assignedCuratorId)) {
                throw bad("ASSIGNED_CURATOR_NOT_ACTIVE", "The assigned curator must have an active curator authorization.");
            }
        }

        UUID id = UUID.randomUUID();
        String status = "DRAFT";
        jdbc.update("""
                INSERT INTO exhibitions (id, title, description, format, organizer_type, organizer_id,
                    created_by_id, assigned_curator_id, visibility, status, starts_at, ends_at, open_call)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, request.title().trim(), request.description().trim(), request.format().trim(),
                organizerType, organizerId, actor.id(), assignedCuratorId,
                visibility, status, timestamp(request.startsAt()), timestamp(request.endsAt()), request.openCall());
        history(id, actor.id(), "EXHIBITION_CREATED", null, status, "Authorized organizer created exhibition.");
        audit.record(actor.id(), "EXHIBITION_CREATED", "exhibition", id.toString(), null, status,
                "Created by authorized " + organizerType.toLowerCase(Locale.ROOT) + " organizer.");
        return getById(id);
    }

    @Transactional(readOnly = true)
    public ExhibitionResponse get(UUID id) {
        ExhibitionResponse exhibition = getById(id);
        AuthenticatedUserSummary actor = users.findCurrentUser().orElse(null);
        boolean manager = actor != null && canManage(exhibition, actor);
        boolean publishedStatus = List.of("UPCOMING", "ACTIVE", "CLOSED").contains(exhibition.status());
        boolean visible = manager || (publishedStatus && !"PRIVATE".equals(exhibition.visibility()));
        if (!visible) throw new DomainException(HttpStatus.NOT_FOUND, "EXHIBITION_NOT_FOUND", "Exhibition was not found.");
        return exhibition;
    }

    @Transactional(readOnly = true)
    public ExhibitionPageResponse browse(int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw bad("INVALID_PAGINATION", "Page must be nonnegative and size must be between 1 and 100.");
        long total = jdbc.queryForObject("SELECT COUNT(*) FROM exhibitions WHERE visibility = 'PUBLIC' AND status IN ('UPCOMING', 'ACTIVE', 'CLOSED')", Long.class);
        var items = jdbc.query("SELECT * FROM exhibitions WHERE visibility = 'PUBLIC' AND status IN ('UPCOMING', 'ACTIVE', 'CLOSED') ORDER BY starts_at NULLS LAST, created_at DESC LIMIT ? OFFSET ?",
                (rs, row) -> map(rs), size, (long) page * size);
        return new ExhibitionPageResponse(items, page, size, total, (int) ((total + size - 1) / size));
    }

    @Transactional(readOnly = true)
    public List<UUID> participatingArtworkIds(UUID exhibitionId) {
        requireVisitorAccessible(exhibitionId);
        return jdbc.query("SELECT artwork_id FROM exhibition_submissions WHERE exhibition_id = ? AND status = 'ACCEPTED' ORDER BY wall_slot NULLS LAST, created_at, artwork_id",
                (rs, row) -> rs.getObject("artwork_id", UUID.class), exhibitionId);
    }

    @Transactional(readOnly = true)
    public List<UUID> favorites() {
        UUID userId = users.requireCurrentUser().id();
        return jdbc.query("SELECT exhibition_id FROM exhibition_favorites WHERE user_id = ? ORDER BY created_at DESC",
                (rs, row) -> rs.getObject("exhibition_id", UUID.class), userId);
    }

    @Transactional
    public void favorite(UUID exhibitionId) {
        UUID userId = users.requireCurrentUser().id();
        requireVisitorAccessible(exhibitionId);
        jdbc.update("INSERT INTO exhibition_favorites (user_id, exhibition_id) VALUES (?, ?) ON CONFLICT (user_id, exhibition_id) DO NOTHING",
                userId, exhibitionId);
        audit.record(userId, "EXHIBITION_FAVORITED", "exhibition", exhibitionId.toString(), null, "FAVORITED",
                "Visitor favorited an accessible exhibition.");
    }

    @Transactional
    public void unfavorite(UUID exhibitionId) {
        UUID userId = users.requireCurrentUser().id();
        jdbc.update("DELETE FROM exhibition_favorites WHERE user_id = ? AND exhibition_id = ?", userId, exhibitionId);
        audit.record(userId, "EXHIBITION_UNFAVORITED", "exhibition", exhibitionId.toString(), "FAVORITED", null,
                "Visitor removed an exhibition favorite.");
    }

    @Transactional
    public void expressPurchaseInterest(UUID exhibitionId, UUID artworkId) {
        UUID userId = users.requireCurrentUser().id();
        requireVisitorAccessible(exhibitionId);
        Boolean participating = jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM exhibition_submissions WHERE exhibition_id = ? AND artwork_id = ? AND status = 'ACCEPTED')",
                Boolean.class, exhibitionId, artworkId);
        if (!Boolean.TRUE.equals(participating)) {
            throw new DomainException(HttpStatus.NOT_FOUND, "EXHIBITION_ARTWORK_NOT_FOUND",
                    "The artwork is not participating in this exhibition.");
        }
        jdbc.update("INSERT INTO exhibition_purchase_interests (id, user_id, exhibition_id, artwork_id) VALUES (?, ?, ?, ?) ON CONFLICT (user_id, exhibition_id, artwork_id) DO NOTHING",
                UUID.randomUUID(), userId, exhibitionId, artworkId);
        audit.record(userId, "EXHIBITION_ARTWORK_INTERESTED", "artwork", artworkId.toString(), null, "INTERESTED",
                "Visitor expressed purchase interest; no reservation or transaction was created.");
    }

    private ExhibitionResponse requireVisitorAccessible(UUID exhibitionId) {
        ExhibitionResponse exhibition = getById(exhibitionId);
        boolean published = List.of("UPCOMING", "ACTIVE", "CLOSED").contains(exhibition.status());
        if (!published || "PRIVATE".equals(exhibition.visibility())) {
            throw new DomainException(HttpStatus.NOT_FOUND, "EXHIBITION_NOT_FOUND", "Exhibition was not found.");
        }
        return exhibition;
    }

    @Transactional
    public ExhibitionResponse transition(UUID id, ExhibitionLifecycleRequest request) {
        AuthenticatedUserSummary actor = users.requireCurrentUser();
        ExhibitionResponse exhibition = requireExhibitionManager(id, actor);
        String next = normalize(request.status());
        if (!allowedTransition(exhibition.status(), next)) {
            throw new DomainException(HttpStatus.CONFLICT, "INVALID_EXHIBITION_TRANSITION",
                    "The requested exhibition lifecycle transition is not permitted.");
        }
        jdbc.update("UPDATE exhibitions SET status = ?, updated_at = NOW() WHERE id = ?", next, id);
        history(id, actor.id(), "LIFECYCLE_CHANGED", exhibition.status(), next, request.reason());
        audit.record(actor.id(), "EXHIBITION_LIFECYCLE_CHANGED", "exhibition", id.toString(), exhibition.status(), next, request.reason());
        return getById(id);
    }

    @Transactional
    public ExhibitionResponse setVisibility(UUID id, String rawVisibility) {
        AuthenticatedUserSummary actor = users.requireCurrentUser();
        ExhibitionResponse exhibition = requireExhibitionManager(id, actor);
        String visibility = normalize(rawVisibility);
        if (!List.of("PUBLIC", "UNLISTED", "PRIVATE").contains(visibility)) {
            throw bad("INVALID_EXHIBITION_VISIBILITY", "Visibility must be PUBLIC, UNLISTED, or PRIVATE.");
        }
        jdbc.update("UPDATE exhibitions SET visibility = ?, updated_at = NOW() WHERE id = ?", visibility, id);
        history(id, actor.id(), "VISIBILITY_CHANGED", exhibition.visibility(), visibility, null);
        audit.record(actor.id(), "EXHIBITION_VISIBILITY_CHANGED", "exhibition", id.toString(), exhibition.visibility(), visibility,
                "Organizer changed exhibition visibility.");
        return getById(id);
    }

    @Transactional
    public void invite(UUID exhibitionId, UUID artistId) {
        AuthenticatedUserSummary actor = users.requireCurrentUser();
        ExhibitionResponse exhibition = requireExhibitionManager(exhibitionId, actor);
        if (!activeArtists.isActiveArtist(artistId)) {
            throw new DomainException(HttpStatus.FORBIDDEN, "ARTIST_NOT_ELIGIBLE",
                    "Invitations can be sent only to artists with an active artist authorization.");
        }
        if ("CANCELLED".equals(exhibition.status()) || "CLOSED".equals(exhibition.status())
                || "ARCHIVED".equals(exhibition.status())) {
            throw new DomainException(HttpStatus.CONFLICT, "EXHIBITION_NOT_ACCEPTING_SUBMISSIONS",
                    "This exhibition is not accepting invitations.");
        }
        UUID invitationId = UUID.randomUUID();
        try {
            jdbc.update("INSERT INTO exhibition_invitations (id, exhibition_id, artist_id, invited_by_id) VALUES (?, ?, ?, ?)",
                    invitationId, exhibitionId, artistId, actor.id());
        } catch (org.springframework.dao.DuplicateKeyException ex) {
            throw new DomainException(HttpStatus.CONFLICT, "ARTIST_ALREADY_INVITED",
                    "This artist has already been invited to the exhibition.");
        }
        history(exhibitionId, actor.id(), "ARTIST_INVITED", null, artistId.toString(), null);
        audit.record(actor.id(), "EXHIBITION_ARTIST_INVITED", "exhibition", exhibitionId.toString(), null,
                artistId.toString(), "Artist invited to submit artwork.");
    }

    @Transactional
    public void submit(UUID exhibitionId, ExhibitionSubmissionRequest request) {
        AuthenticatedUserSummary actor = users.requireCurrentUser();
        if (!actor.hasRole("ARTIST")) throw forbidden("An active artist role is required to submit artwork.");
        ExhibitionResponse exhibition = get(exhibitionId);
        boolean invited = jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM exhibition_invitations WHERE exhibition_id = ? AND artist_id = ? AND status = 'PENDING')",
                Boolean.class, exhibitionId, actor.id());
        if (!exhibition.openCall() && !invited) {
            throw new DomainException(HttpStatus.FORBIDDEN, "EXHIBITION_SUBMISSION_NOT_ALLOWED",
                    "This exhibition is not an open call and you do not have an active invitation.");
        }
        if (!List.of("UPCOMING", "ACTIVE").contains(exhibition.status())) {
            throw new DomainException(HttpStatus.CONFLICT, "EXHIBITION_NOT_ACCEPTING_SUBMISSIONS",
                    "Submissions are accepted only while an exhibition is UPCOMING or ACTIVE.");
        }
        eligibleArtwork.requireOwnedEligibleArtwork(request.artworkId(), actor.id());
        UUID invitationId = invited ? jdbc.queryForObject("SELECT id FROM exhibition_invitations WHERE exhibition_id = ? AND artist_id = ? AND status = 'PENDING'",
                UUID.class, exhibitionId, actor.id()) : null;
        try {
            jdbc.update("INSERT INTO exhibition_submissions (id, exhibition_id, artwork_id, artist_id, invitation_id, curator_note) VALUES (?, ?, ?, ?, ?, ?)",
                    UUID.randomUUID(), exhibitionId, request.artworkId(), actor.id(), invitationId, request.curatorNote());
        } catch (org.springframework.dao.DuplicateKeyException ex) {
            throw new DomainException(HttpStatus.CONFLICT, "ARTWORK_ALREADY_SUBMITTED",
                    "This artwork has already been submitted to the exhibition.");
        }
        if (invitationId != null) jdbc.update("UPDATE exhibition_invitations SET status = 'SUBMITTED' WHERE id = ?", invitationId);
        history(exhibitionId, actor.id(), "ARTWORK_SUBMITTED", null, request.artworkId().toString(), null);
        audit.record(actor.id(), "EXHIBITION_ARTWORK_SUBMITTED", "exhibition", exhibitionId.toString(), null,
                request.artworkId().toString(), "Artist submitted artwork for selection.");
    }

    @Transactional
    public void decide(UUID exhibitionId, UUID submissionId, ExhibitionDecisionRequest request) {
        AuthenticatedUserSummary actor = users.requireCurrentUser();
        ExhibitionResponse exhibition = getById(exhibitionId);
        if (!actor.hasRole("CURATOR") || !actor.id().equals(exhibition.assignedCuratorId())) {
            throw forbidden("Only the assigned active curator can decide exhibition submissions.");
        }
        if (!List.of("UNDER_REVIEW", "UPCOMING").contains(exhibition.status())) {
            throw new DomainException(HttpStatus.CONFLICT, "EXHIBITION_NOT_REVIEWING_SUBMISSIONS",
                    "Selection decisions can be recorded only while an exhibition is under review or upcoming.");
        }
        String decision = normalize(request.decision());
        if (!"ACCEPTED".equals(decision) && !"REJECTED".equals(decision)) {
            throw bad("INVALID_SELECTION_DECISION", "Decision must be ACCEPTED or REJECTED.");
        }
        String current = jdbc.query("SELECT status FROM exhibition_submissions WHERE id = ? AND exhibition_id = ?",
                rs -> rs.next() ? rs.getString(1) : null, submissionId, exhibitionId);
        if (current == null) throw new DomainException(HttpStatus.NOT_FOUND, "SUBMISSION_NOT_FOUND", "Submission was not found.");
        jdbc.update("UPDATE exhibition_submissions SET status = ?, wall_slot = ? WHERE id = ?",
                decision, "ACCEPTED".equals(decision) ? request.wallSlot() : null, submissionId);
        jdbc.update("INSERT INTO exhibition_selection_history (id, submission_id, actor_id, decision, note) VALUES (?, ?, ?, ?, ?)",
                UUID.randomUUID(), submissionId, actor.id(), decision, request.note());
        history(exhibitionId, actor.id(), "SELECTION_DECIDED", current, decision,
                request.note() == null ? "Curatorial selection decision recorded." : request.note());
        audit.record(actor.id(), "EXHIBITION_SELECTION_" + decision, "exhibition_submission", submissionId.toString(),
                current, decision, request.note());
    }

    private ExhibitionResponse requireExhibitionManager(UUID id, AuthenticatedUserSummary actor) {
        ExhibitionResponse exhibition = getById(id);
        if ("INSTITUTION".equals(exhibition.organizerType())) {
            institutionAuthorization.requireCanOrganizeExhibition(exhibition.organizerId(), actor.id());
        } else if (!actor.hasRole("CURATOR") || !actor.id().equals(exhibition.assignedCuratorId())) {
            throw forbidden("Only the assigned active curator can manage this exhibition.");
        }
        return exhibition;
    }

    private boolean canManage(ExhibitionResponse exhibition, AuthenticatedUserSummary actor) {
        if ("CURATOR".equals(exhibition.organizerType())) {
            return actor.hasRole("CURATOR") && actor.id().equals(exhibition.assignedCuratorId());
        }
        return institutionAuthorization.canOrganizeExhibition(exhibition.organizerId(), actor.id());
    }

    private boolean allowedTransition(String current, String next) {
        return switch (current) {
            case "DRAFT" -> List.of("UNDER_REVIEW", "CANCELLED").contains(next);
            case "UNDER_REVIEW" -> List.of("UPCOMING", "REJECTED", "CANCELLED").contains(next);
            case "UPCOMING" -> List.of("ACTIVE", "CANCELLED").contains(next);
            case "ACTIVE" -> List.of("CLOSED", "CANCELLED").contains(next);
            case "CLOSED", "REJECTED", "CANCELLED" -> "ARCHIVED".equals(next);
            default -> false;
        };
    }

    private ExhibitionResponse getById(UUID id) {
        return jdbc.query("SELECT * FROM exhibitions WHERE id = ?", (rs, row) -> map(rs), id).stream()
                .findFirst().orElseThrow(() -> new DomainException(HttpStatus.NOT_FOUND,
                        "EXHIBITION_NOT_FOUND", "Exhibition was not found."));
    }

    private void history(UUID exhibitionId, UUID actorId, String action, String previous, String next, String reason) {
        jdbc.update("INSERT INTO exhibition_history (id, exhibition_id, actor_id, action, previous_state, new_state, reason) VALUES (?, ?, ?, ?, ?, ?, ?)",
                UUID.randomUUID(), exhibitionId, actorId, action, previous, next, reason);
    }

    private ExhibitionResponse map(ResultSet rs) throws SQLException {
        return new ExhibitionResponse(rs.getObject("id", UUID.class), rs.getString("title"),
                rs.getString("description"), rs.getString("format"), rs.getString("organizer_type"),
                rs.getObject("organizer_id", UUID.class), rs.getObject("created_by_id", UUID.class),
                rs.getObject("assigned_curator_id", UUID.class), rs.getString("visibility"), rs.getString("status"),
                instant(rs.getTimestamp("starts_at")), instant(rs.getTimestamp("ends_at")),
                rs.getBoolean("open_call"), instant(rs.getTimestamp("created_at")), instant(rs.getTimestamp("updated_at")));
    }

    private static Instant instant(Timestamp value) { return value == null ? null : value.toInstant(); }
    private static Timestamp timestamp(Instant value) { return value == null ? null : Timestamp.from(value); }
    private static String normalize(String value) { return value == null ? "" : value.trim().toUpperCase(Locale.ROOT); }
    private static DomainException bad(String code, String message) { return new DomainException(HttpStatus.BAD_REQUEST, code, message); }
    private static DomainException forbidden(String message) { return new DomainException(HttpStatus.FORBIDDEN, "EXHIBITION_FORBIDDEN", message); }
}

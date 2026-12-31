package com.artcenter.identity.application;

import com.artcenter.admin.infrastructure.AuditLogRepository;
import com.artcenter.artwork.application.ArtworkDraftView;
import com.artcenter.artwork.infrastructure.ArtworkRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.api.ArtistApplicationRequest;
import com.artcenter.identity.api.ArtistApplicationResponse;
import com.artcenter.identity.api.PendingArtistWorkspaceResponse;
import com.artcenter.identity.api.PrivateDraftRequest;
import com.artcenter.identity.api.UpdatePendingApplicationRequest;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class PendingArtistWorkspaceServiceTest {

    @Autowired
    private ArtistApplicationService applicationService;

    @Autowired
    private PendingArtistWorkspaceService workspaceService;

    @Autowired
    private ArtistApplicationReviewService reviewService;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private ArtworkRepository artworkRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private UserAccount createVerifiedUser(String prefix) {
        UUID id = UUID.randomUUID();
        UserAccount user = new UserAccount(
                id,
                prefix + "-" + id.toString().substring(0, 8) + "@example.com",
                "+2519" + Math.abs(id.hashCode() % 100000000 + 10000000),
                "Test",
                "User",
                true,
                true,
                "ACTIVE"
        );
        return userAccountRepository.save(user);
    }

    private void grantRole(UserAccount user, String roleType) {
        userRoleRepository.save(new UserRole(UUID.randomUUID(), user.getId(), roleType, "ACTIVE"));
    }

    private void authenticateAs(UserAccount user) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user.getEmail(), "N/A", Collections.emptyList())
        );
    }

    private void submitPendingApplicationFor(UserAccount user, String displayName) {
        authenticateAs(user);
        applicationService.submitApplication(new ArtistApplicationRequest(
                displayName,
                "Addis Ababa, Ethiopia",
                "Painting",
                "https://studio.example.com",
                "Ethiopian contemporary painter working with layered mineral pigments and linen.",
                List.of("https://portfolio.example.com/work-1"),
                true,
                null
        ));
    }

    @Test
    void userWithoutPendingApplicationReceives403WhenAccessingWorkspace() {
        UserAccount buyer = createVerifiedUser("buyer");
        grantRole(buyer, "BUYER");
        authenticateAs(buyer);

        assertThatThrownBy(() -> workspaceService.getMyWorkspace())
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(de.getCode()).isEqualTo("PENDING_WORKSPACE_FORBIDDEN");
                });
    }

    @Test
    void pendingApplicantCanLoadWorkspaceUpdateDossierAndCrudPrivateDraftsWithoutGainingArtistRole() {
        UserAccount applicant = createVerifiedUser("applicant");
        submitPendingApplicationFor(applicant, "Selamawit Tadesse");

        PendingArtistWorkspaceResponse initialWorkspace = workspaceService.getMyWorkspace();
        assertThat(initialWorkspace.publishingAllowed()).isFalse();
        assertThat(initialWorkspace.adminView()).isFalse();
        assertThat(initialWorkspace.application().status()).isEqualTo("PENDING");
        assertThat(initialWorkspace.privateDrafts()).isEmpty();

        ArtistApplicationResponse updatedApp = workspaceService.updatePendingApplication(
                new UpdatePendingApplicationRequest(
                        "Selamawit Studio",
                        "Bahir Dar, Ethiopia",
                        "Mixed Media",
                        "https://selamawit.studio.example.com",
                        "Updated artist statement describing large-scale mixed media works on handmade paper.",
                        List.of("https://portfolio.example.com/new-work", "/images/artworks/art-02.jpg")
                )
        );
        assertThat(updatedApp.status()).isEqualTo("PENDING");
        assertThat(updatedApp.displayName()).isEqualTo("Selamawit Studio");
        assertThat(userRoleRepository.findAllByUserIdAndAuthorizationState(applicant.getId(), "ACTIVE"))
                .extracting("roleType")
                .doesNotContain("ARTIST");

        ArtworkDraftView createdDraft = workspaceService.createPrivateDraft(new PrivateDraftRequest(
                "Addis Dusk Study",
                "Oil on Linen",
                "90 x 120 cm",
                2026,
                new BigDecimal("48000"),
                "Painting",
                "Warm evening horizon over Entoto hills.",
                "/images/artworks/art-01.jpg",
                true,
                null,
                null
        ));

        assertThat(createdDraft.lifecycleState()).isEqualTo("DRAFT");
        assertThat(createdDraft.visibility()).isEqualTo("PRIVATE");
        assertThat(createdDraft.artistName()).isEqualTo("Selamawit Studio");
        assertThat(artworkRepository.findById(createdDraft.id())).isPresent();

        ArtworkDraftView updatedDraft = workspaceService.updatePrivateDraft(
                createdDraft.id(),
                new PrivateDraftRequest(
                        "Addis Dusk Study II",
                        "Oil on Linen",
                        "100 x 130 cm",
                        2026,
                        new BigDecimal("52000"),
                        "Painting",
                        "Revised diptych framing.",
                        "/images/artworks/art-03.jpg",
                        true,
                        "DRAFT",
                        "PRIVATE"
                )
        );
        assertThat(updatedDraft.title()).isEqualTo("Addis Dusk Study II");
        assertThat(updatedDraft.lifecycleState()).isEqualTo("DRAFT");
        assertThat(updatedDraft.visibility()).isEqualTo("PRIVATE");

        PendingArtistWorkspaceResponse loaded = workspaceService.getMyWorkspace();
        assertThat(loaded.privateDrafts()).hasSize(1);
        assertThat(loaded.privateDrafts().get(0).title()).isEqualTo("Addis Dusk Study II");

        workspaceService.deletePrivateDraft(createdDraft.id());
        assertThat(artworkRepository.findById(createdDraft.id())).isEmpty();
        assertThat(auditLogRepository.findAll())
                .extracting("action")
                .contains(
                        "ARTIST_APPLICATION_UPDATED",
                        "PRIVATE_ARTWORK_DRAFT_CREATED",
                        "PRIVATE_ARTWORK_DRAFT_UPDATED",
                        "PRIVATE_ARTWORK_DRAFT_DELETED"
                );
    }

    @Test
    void publicationAttemptIsRejectedWith403PublicationForbidden() {
        UserAccount applicant = createVerifiedUser("pubblock");
        submitPendingApplicationFor(applicant, "Dawit Kebede");

        assertThatThrownBy(() -> workspaceService.createPrivateDraft(new PrivateDraftRequest(
                "Unauthorized Public Work",
                "Acrylic",
                "60 x 80 cm",
                2026,
                new BigDecimal("18000"),
                "Painting",
                "Trying to bypass draft lock",
                null,
                true,
                "PUBLISHED",
                "PUBLIC"
        )))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(de.getCode()).isEqualTo("PUBLICATION_FORBIDDEN");
                });
    }

    @Test
    void nonOwnerPendingApplicantCannotModifyAnotherApplicantsDraft() {
        UserAccount owner = createVerifiedUser("owner");
        submitPendingApplicationFor(owner, "Owner Artist");
        ArtworkDraftView ownerDraft = workspaceService.createPrivateDraft(new PrivateDraftRequest(
                "Private Composition",
                "Oil on Canvas",
                "50 x 70 cm",
                2026,
                new BigDecimal("15000"),
                "Painting",
                null,
                null,
                false,
                null,
                null
        ));

        UserAccount otherApplicant = createVerifiedUser("other");
        submitPendingApplicationFor(otherApplicant, "Other Applicant");

        assertThatThrownBy(() -> workspaceService.updatePrivateDraft(
                ownerDraft.id(),
                new PrivateDraftRequest(
                        "Hijacked Title",
                        "Oil on Canvas",
                        "50 x 70 cm",
                        2026,
                        new BigDecimal("15000"),
                        null,
                        null,
                        null,
                        false,
                        null,
                        null
                )
        ))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(de.getCode()).isEqualTo("DRAFT_FORBIDDEN");
                });
    }

    @Test
    void adminCanInspectPendingApplicantsWorkspaceWhileNonAdminIsRejected() {
        UserAccount applicant = createVerifiedUser("inspectee");
        submitPendingApplicationFor(applicant, "Hanna Girma");
        workspaceService.createPrivateDraft(new PrivateDraftRequest(
                "Staged Etching",
                "Drypoint on Paper",
                "40 x 50 cm",
                2026,
                new BigDecimal("12000"),
                "Printmaking",
                null,
                null,
                true,
                null,
                null
        ));

        UserAccount nonAdmin = createVerifiedUser("curator");
        grantRole(nonAdmin, "CURATOR");
        authenticateAs(nonAdmin);
        assertThatThrownBy(() -> workspaceService.getWorkspaceForApplicant(applicant.getId()))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(de.getCode()).isEqualTo("WORKSPACE_FORBIDDEN");
                });

        UserAccount admin = createVerifiedUser("admin");
        grantRole(admin, "ADMIN");
        authenticateAs(admin);
        PendingArtistWorkspaceResponse adminInspection = workspaceService.getWorkspaceForApplicant(applicant.getId());
        assertThat(adminInspection.adminView()).isTrue();
        assertThat(adminInspection.publishingAllowed()).isFalse();
        assertThat(adminInspection.application().displayName()).isEqualTo("Hanna Girma");
        assertThat(adminInspection.privateDrafts()).hasSize(1);
    }

    @Test
    void rejectedApplicationResubmissionRetainsPriorDecisionAndPrivateDraft() {
        UserAccount applicant = createVerifiedUser("resubmit");
        submitPendingApplicationFor(applicant, "Original Studio");
        var originalApplication = applicationService.getMyApplication();
        ArtworkDraftView draft = workspaceService.createPrivateDraft(new PrivateDraftRequest(
                "Work kept during review", "Oil", "40 x 50 cm", 2025, new BigDecimal("9000"),
                "Painting", "Private work", "/images/artworks/art-01.jpg", true, null, null));

        UserAccount admin = createVerifiedUser("reviewer");
        grantRole(admin, "ADMIN");
        authenticateAs(admin);
        reviewService.decide(originalApplication.id(), "REJECT", "Add stronger portfolio evidence.");

        authenticateAs(applicant);
        var resubmitted = applicationService.resubmitApplication(new ArtistApplicationRequest(
                "Revised Studio", "Addis Ababa", "Mixed Media", "https://revised.example.com",
                "Revised application with expanded portfolio context and exhibition details.",
                List.of("https://revised.example.com/work"), true, null));

        assertThat(resubmitted.id()).isEqualTo(originalApplication.id());
        assertThat(resubmitted.status()).isEqualTo("PENDING");
        assertThat(resubmitted.displayName()).isEqualTo("Revised Studio");
        assertThat(applicationService.getMyApplicationHistory())
                .extracting(entry -> entry.action())
                .containsExactly("SUBMITTED", "REJECTED", "RESUBMITTED");
        assertThat(applicationService.getMyApplicationHistory().get(1).note())
                .isEqualTo("Add stronger portfolio evidence.");
        assertThat(workspaceService.getMyWorkspace().privateDrafts())
                .extracting(ArtworkDraftView::id)
                .containsExactly(draft.id());
    }

    @Test
    void oldIncompleteDraftAndSubmittedApplicationRemainAvailable() {
        UserAccount applicant = createVerifiedUser("retained");
        submitPendingApplicationFor(applicant, "Retained Studio");
        var submitted = applicationService.getMyApplication();
        ArtworkDraftView draft = workspaceService.createPrivateDraft(new PrivateDraftRequest(
                "Unfinished Study", "Charcoal", "30 x 40 cm", 2024, new BigDecimal("5000"),
                "Drawing", "Still in progress", "/images/artworks/art-02.jpg", false, null, null));
        Timestamp agedTimestamp = Timestamp.from(Instant.parse("2000-01-01T00:00:00Z"));
        jdbcTemplate.update("UPDATE artist_applications SET submitted_at = ? WHERE id = ?",
                agedTimestamp, submitted.id());
        jdbcTemplate.update("UPDATE artworks SET created_at = ? WHERE id = ?", agedTimestamp, draft.id());

        assertThat(applicationService.getMyApplication().status()).isEqualTo("PENDING");
        assertThat(workspaceService.getMyWorkspace().privateDrafts())
                .extracting(ArtworkDraftView::id)
                .containsExactly(draft.id());
    }
}

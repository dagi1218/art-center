package com.artcenter.identity.application;

import com.artcenter.admin.infrastructure.AuditLogRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.api.ArtistApplicationRequest;
import com.artcenter.identity.api.ArtistApplicationResponse;
import com.artcenter.identity.api.ArtistInvitationRequest;
import com.artcenter.identity.api.ArtistInvitationResponse;
import com.artcenter.identity.domain.ArtistInvitation;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.ArtistInvitationRepository;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@RecordApplicationEvents
class ArtistInvitationServiceTest {

    @Autowired
    private ArtistInvitationService invitationService;

    @Autowired
    private ArtistApplicationService applicationService;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private ArtistInvitationRepository invitationRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private ApplicationEvents applicationEvents;

    @AfterEach
    void clearAuth() {
        SecurityContextHolder.clearContext();
    }

    private UserAccount createUser(String email, String role) {
        UUID id = UUID.randomUUID();
        UserAccount user = userAccountRepository.save(new UserAccount(
                id,
                email,
                "+2519" + Math.abs(id.hashCode() % 100000000 + 10000000),
                "Test",
                "User",
                true,
                true,
                "ACTIVE"
        ));
        if (role != null) {
            userRoleRepository.save(new UserRole(UUID.randomUUID(), id, role, "ACTIVE"));
        }
        return user;
    }

    private void authenticateAs(UserAccount user) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user.getEmail(), "N/A", Collections.emptyList())
        );
    }

    @Test
    void curatorIssuesInvitationWritesAuditAndPublishesEvent() {
        UserAccount curator = createUser("curator-" + UUID.randomUUID() + "@artcenter.et", "CURATOR");
        authenticateAs(curator);

        ArtistInvitationResponse issued = invitationService.issueInvitation(
                new ArtistInvitationRequest("NewArtist@Studio.ET", "Invited after Addis Open Studio")
        );

        assertThat(issued.status()).isEqualTo("ISSUED");
        assertThat(issued.inviteeEmail()).isEqualTo("newartist@studio.et");
        assertThat(issued.token()).isNotBlank();
        assertThat(auditLogRepository.findAllByTargetTypeAndTargetId("ARTIST_INVITATION", issued.id().toString()))
                .anyMatch(entry -> "ARTIST_INVITATION_ISSUED".equals(entry.getAction()));
        assertThat(applicationEvents.stream(ArtistInvitationIssuedEvent.class).count()).isEqualTo(1);
    }

    @Test
    void ordinaryUserCannotIssueInvitation() {
        UserAccount buyer = createUser("buyer-" + UUID.randomUUID() + "@artcenter.et", "BUYER");
        authenticateAs(buyer);

        assertThatThrownBy(() -> invitationService.issueInvitation(
                new ArtistInvitationRequest("someone@studio.et", null)
        ))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void intendedUserAcceptsInvitationWithoutReceivingArtistRoleAndAudits() {
        UserAccount admin = createUser("admin-" + UUID.randomUUID() + "@artcenter.et", "ADMIN");
        authenticateAs(admin);
        String inviteeEmail = "invitee-" + UUID.randomUUID() + "@artcenter.et";
        ArtistInvitationResponse issued = invitationService.issueInvitation(
                new ArtistInvitationRequest(inviteeEmail, "Curated invite")
        );

        UserAccount invitee = createUser(inviteeEmail, "BUYER");
        authenticateAs(invitee);
        ArtistInvitationResponse accepted = invitationService.acceptInvitation(issued.token());

        assertThat(accepted.status()).isEqualTo("ACCEPTED");
        assertThat(accepted.acceptedAt()).isNotNull();
        assertThat(userRoleRepository.findAllByUserIdAndAuthorizationState(invitee.getId(), "ACTIVE"))
                .noneMatch(r -> "ARTIST".equals(r.getRoleType()));
        assertThat(auditLogRepository.findAllByTargetTypeAndTargetId("ARTIST_INVITATION", issued.id().toString()))
                .anyMatch(entry -> "ARTIST_INVITATION_ACCEPTED".equals(entry.getAction()));
        assertThat(applicationEvents.stream(ArtistInvitationAcceptedEvent.class).count()).isEqualTo(1);
    }

    @Test
    void differentAccountCannotAcceptOrReuseOtherPersonsInvitation() {
        UserAccount curator = createUser("curator-" + UUID.randomUUID() + "@artcenter.et", "CURATOR");
        authenticateAs(curator);
        ArtistInvitationResponse issued = invitationService.issueInvitation(
                new ArtistInvitationRequest("target-" + UUID.randomUUID() + "@artcenter.et", null)
        );

        UserAccount intruder = createUser("intruder-" + UUID.randomUUID() + "@artcenter.et", "BUYER");
        authenticateAs(intruder);

        assertThatThrownBy(() -> invitationService.acceptInvitation(issued.token()))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(de.getCode()).isEqualTo("INVITATION_EMAIL_MISMATCH");
                });
    }

    @Test
    void expiredInvitationCannotBeAccepted() {
        UserAccount admin = createUser("admin-" + UUID.randomUUID() + "@artcenter.et", "ADMIN");
        String email = "late-" + UUID.randomUUID() + "@artcenter.et";
        ArtistInvitation expired = invitationRepository.save(new ArtistInvitation(
                UUID.randomUUID(),
                "expired-token-" + UUID.randomUUID(),
                email,
                admin.getId(),
                null,
                Instant.now().minus(1, ChronoUnit.HOURS)
        ));

        UserAccount invitee = createUser(email, "BUYER");
        authenticateAs(invitee);

        assertThatThrownBy(() -> invitationService.acceptInvitation(expired.getToken()))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(de.getCode()).isEqualTo("INVITATION_EXPIRED");
                });
    }

    @Test
    void submittingApplicationWithIssuedInvitationAutoAcceptsAndLinksToken() {
        UserAccount admin = createUser("admin-" + UUID.randomUUID() + "@artcenter.et", "ADMIN");
        authenticateAs(admin);
        String email = "linked-" + UUID.randomUUID() + "@artcenter.et";
        ArtistInvitationResponse issued = invitationService.issueInvitation(
                new ArtistInvitationRequest(email, "Fast-track application")
        );

        UserAccount invitee = createUser(email, "BUYER");
        authenticateAs(invitee);

        ArtistApplicationResponse app = applicationService.submitApplication(new ArtistApplicationRequest(
                "Selamawit Tadesse",
                "Addis Ababa",
                "Painting",
                null,
                "Painting contemporary light and architectural textures in Addis Ababa.",
                List.of("https://portfolio.example.com/1"),
                true,
                issued.token()
        ));

        assertThat(app.status()).isEqualTo("PENDING");
        ArtistInvitationResponse refreshed = invitationService.getInvitation(issued.token());
        assertThat(refreshed.status()).isEqualTo("ACCEPTED");
    }
}

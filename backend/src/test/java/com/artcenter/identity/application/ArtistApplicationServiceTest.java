package com.artcenter.identity.application;

import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.api.ArtistApplicationRequest;
import com.artcenter.identity.api.ArtistApplicationResponse;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.ArtistApplicationRepository;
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

import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@RecordApplicationEvents
class ArtistApplicationServiceTest {

    @Autowired
    private ArtistApplicationService applicationService;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private ArtistApplicationRepository applicationRepository;

    @Autowired
    private ArtistApplicationReviewService reviewService;

    @Autowired
    private ApplicationEvents applicationEvents;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private UserAccount createUser(boolean emailVerified, boolean phoneVerified) {
        UUID id = UUID.randomUUID();
        UserAccount user = new UserAccount(
                id,
                "user-" + id.toString().substring(0, 8) + "@example.com",
                "+2519" + Math.abs(id.hashCode() % 100000000 + 10000000),
                "Abebe",
                "Bikila",
                emailVerified,
                phoneVerified,
                (emailVerified && phoneVerified) ? "ACTIVE" : "PENDING_VERIFICATION"
        );
        return userAccountRepository.save(user);
    }

    private void authenticateAs(UserAccount user) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user.getEmail(), "N/A", Collections.emptyList())
        );
    }

    private ArtistApplicationRequest validRequest() {
        return new ArtistApplicationRequest(
                "Selamawit Tadesse",
                "Addis Ababa, Ethiopia",
                "Painting",
                "https://instagram.com/selamawit.studio",
                "Visual artist painting Ethiopian architecture at dusk using warm mineral oils.",
                List.of("https://portfolio.example.com/work-1", "/images/artworks/art-01.jpg"),
                true,
                null
        );
    }

    @Test
    void verifiedUserSubmitsPendingApplicationWithoutGainingArtistRoleAndPublishesEvent() {
        UserAccount user = createUser(true, true);
        authenticateAs(user);

        ArtistApplicationResponse response = applicationService.submitApplication(validRequest());

        assertThat(response.status()).isEqualTo("PENDING");
        assertThat(response.applicantId()).isEqualTo(user.getId());
        assertThat(applicationRepository.findById(response.id())).isPresent();
        assertThat(userRoleRepository.findAllByUserIdAndAuthorizationState(user.getId(), "ACTIVE"))
                .noneMatch(r -> "ARTIST".equals(r.getRoleType()));
        assertThat(applicationEvents.stream(ArtistApplicationSubmittedEvent.class).count()).isEqualTo(1);

        ArtistApplicationResponse fetched = applicationService.getMyApplication();
        assertThat(fetched.id()).isEqualTo(response.id());
    }

    @Test
    void unverifiedContactIsRejectedWith403() {
        UserAccount user = createUser(true, false);
        authenticateAs(user);

        assertThatThrownBy(() -> applicationService.submitApplication(validRequest()))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(de.getCode()).isEqualTo("CONTACT_VERIFICATION_REQUIRED");
                });
    }

    @Test
    void duplicatePendingApplicationIsRejectedWith409() {
        UserAccount user = createUser(true, true);
        authenticateAs(user);

        applicationService.submitApplication(validRequest());

        assertThatThrownBy(() -> applicationService.submitApplication(validRequest()))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(de.getCode()).isEqualTo("DUPLICATE_PENDING_APPLICATION");
                });
    }

    @Test
    void existingArtistIsRejectedWith409() {
        UserAccount user = createUser(true, true);
        userRoleRepository.save(new UserRole(UUID.randomUUID(), user.getId(), "ARTIST", "ACTIVE"));
        authenticateAs(user);

        assertThatThrownBy(() -> applicationService.submitApplication(validRequest()))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(de.getCode()).isEqualTo("ALREADY_AUTHORIZED_ARTIST");
                });
    }

    @Test
    void rejectedApplicantCanResubmitAndHistoryRetainsPriorDecision() {
        UserAccount applicant = createUser(true, true);
        UserAccount admin = createUser(true, true);
        userRoleRepository.save(new UserRole(UUID.randomUUID(), admin.getId(), "ADMIN", "ACTIVE"));

        authenticateAs(applicant);
        ArtistApplicationResponse submitted = applicationService.submitApplication(validRequest());

        authenticateAs(admin);
        reviewService.decide(submitted.id(), "REJECT", "Please include higher-resolution portfolio links.");

        authenticateAs(applicant);
        ArtistApplicationRequest revised = new ArtistApplicationRequest(
                "Selamawit Tadesse Studio",
                "Addis Ababa, Ethiopia",
                "Painting",
                "https://selamawit.art",
                "Revised statement with updated exhibition references and verified portfolio works.",
                List.of("https://selamawit.art/series-2026"),
                true,
                null
        );
        ArtistApplicationResponse resubmitted = applicationService.resubmitApplication(revised);

        assertThat(resubmitted.status()).isEqualTo("PENDING");
        assertThat(resubmitted.displayName()).isEqualTo("Selamawit Tadesse Studio");
        assertThat(resubmitted.reviewerNote()).isNull();
        assertThat(userRoleRepository.findAllByUserIdAndAuthorizationState(applicant.getId(), "ACTIVE"))
                .noneMatch(r -> "ARTIST".equals(r.getRoleType()));

        var history = applicationService.getMyApplicationHistory();
        assertThat(history).extracting(h -> h.action())
                .containsExactly("SUBMITTED", "REJECTED", "RESUBMITTED");
        assertThat(history.get(1).note()).isEqualTo("Please include higher-resolution portfolio links.");

        assertThatThrownBy(() -> applicationService.resubmitApplication(revised))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> assertThat(((DomainException) ex).getCode()).isEqualTo("RESUBMISSION_NOT_ALLOWED"));
    }
}

package com.artcenter.identity.application;

import com.artcenter.admin.infrastructure.AuditLogRepository;
import com.artcenter.common.exception.DomainException;
import com.artcenter.identity.api.InstitutionProfileResponse;
import com.artcenter.identity.api.InstitutionRepresentativeRequest;
import com.artcenter.identity.api.InstitutionRequest;
import com.artcenter.identity.domain.RepresentativeScope;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.infrastructure.InstitutionRepresentativeRepository;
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
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class InstitutionServiceTest {

    @Autowired
    private InstitutionService institutionService;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private InstitutionRepresentativeRepository representativeRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private UserAccount createUser(String prefix, boolean contactVerified) {
        UUID id = UUID.randomUUID();
        UserAccount user = new UserAccount(
                id,
                prefix + "-" + id.toString().substring(0, 8) + "@example.com",
                "+2519" + Math.abs(id.hashCode() % 100000000 + 10000000),
                "Test",
                "Rep",
                contactVerified,
                contactVerified,
                contactVerified ? "ACTIVE" : "PENDING_VERIFICATION"
        );
        return userAccountRepository.save(user);
    }

    private void authenticateAs(UserAccount user) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user.getEmail(), "N/A", Collections.emptyList())
        );
    }

    @Test
    void unverifiedContactUserCannotCreateInstitution() {
        UserAccount unverified = createUser("unverified", false);
        authenticateAs(unverified);

        assertThatThrownBy(() -> institutionService.createInstitution(new InstitutionRequest(
                "Entoto Contemporary Space",
                "GALLERY",
                "Addis Ababa, Ethiopia",
                "An independent exhibition space dedicated to contemporary Ethiopian art.",
                "https://entoto.example.com"
        )))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(de.getCode()).isEqualTo("CONTACT_VERIFICATION_REQUIRED");
                });
    }

    @Test
    void verifiedUserCreatesInstitutionInUnverifiedStateAndCannotUseVerifiedPrivileges() {
        UserAccount rep = createUser("rep", true);
        authenticateAs(rep);

        InstitutionProfileResponse created = institutionService.createInstitution(new InstitutionRequest(
                "Entoto Contemporary Space",
                "ART_SPACE",
                "Addis Ababa, Ethiopia",
                "Contemporary art space hosting curated residencies, archives, and regional exhibitions.",
                "https://entoto.example.com"
        ));

        assertThat(created.verificationStatus()).isEqualTo("UNVERIFIED");
        assertThat(created.verifiedPrivilegesEnabled()).isFalse();
        assertThat(created.canManage()).isTrue();
        assertThat(created.institutionType()).isEqualTo("ART_SPACE");

        assertThat(representativeRepository.findByInstitutionIdAndUserIdAndStatus(
                created.id(), rep.getId(), "ACTIVE"
        )).isPresent().get().satisfies(member ->
                assertThat(member.getPermissionScope()).isEqualTo(RepresentativeScope.MANAGER)
        );

        assertThatThrownBy(() -> institutionService.requireVerifiedInstitution(created.id()))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(de.getCode()).isEqualTo("INSTITUTION_NOT_VERIFIED");
                });

        assertThat(institutionService.listMyInstitutions()).hasSize(1);
    }

    @Test
    void authorizedRepresentativeUpdatesPermittedFieldsWithoutEscalatingVerificationStatus() {
        UserAccount rep = createUser("owner", true);
        authenticateAs(rep);

        InstitutionProfileResponse created = institutionService.createInstitution(new InstitutionRequest(
                "Abyssinia Fine Arts Guild",
                "GALLERY",
                "Addis Ababa, Ethiopia",
                "A collector-supported gallery presenting emerging painters across East Africa.",
                null
        ));

        InstitutionProfileResponse updated = institutionService.updateInstitution(
                created.id(),
                new InstitutionRequest(
                        "Abyssinia Fine Arts Foundation",
                        "FOUNDATION",
                        "Bahir Dar, Ethiopia",
                        "Non-profit cultural foundation archiving modern Ethiopian painting and sculpture.",
                        "https://abyssinia.example.org"
                )
        );

        assertThat(updated.name()).isEqualTo("Abyssinia Fine Arts Foundation");
        assertThat(updated.institutionType()).isEqualTo("FOUNDATION");
        assertThat(updated.location()).isEqualTo("Bahir Dar, Ethiopia");
        assertThat(updated.verificationStatus()).isEqualTo("UNVERIFIED");
        assertThat(updated.verifiedPrivilegesEnabled()).isFalse();

        assertThat(auditLogRepository.findAll())
                .extracting("action")
                .contains("INSTITUTION_CREATED", "INSTITUTION_UPDATED");
    }

    @Test
    void nonRepresentativeReceives403WhenUpdatingAnotherUsersInstitution() {
        UserAccount creator = createUser("creator", true);
        authenticateAs(creator);
        InstitutionProfileResponse created = institutionService.createInstitution(new InstitutionRequest(
                "Zoma Studio Partner",
                "CULTURAL_CENTER",
                "Addis Ababa, Ethiopia",
                "Cultural center focused on earth architecture and site-specific public commissions.",
                null
        ));

        UserAccount outsider = createUser("outsider", true);
        authenticateAs(outsider);
        assertThatThrownBy(() -> institutionService.updateInstitution(
                created.id(),
                new InstitutionRequest(
                        "Hijacked Center",
                        "CULTURAL_CENTER",
                        "Addis Ababa, Ethiopia",
                        "Attempted unauthorized update of institutional profile fields.",
                        null
                )
        ))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(de.getCode()).isEqualTo("INSTITUTION_FORBIDDEN");
                });
    }

    @Test
    void duplicateInstitutionNameReturns409Conflict() {
        UserAccount first = createUser("first", true);
        authenticateAs(first);
        institutionService.createInstitution(new InstitutionRequest(
                "Addis Modern Museum",
                "MUSEUM",
                "Addis Ababa, Ethiopia",
                "Permanent public collection of twentieth-century Ethiopian modernist works.",
                null
        ));

        UserAccount second = createUser("second", true);
        authenticateAs(second);
        assertThatThrownBy(() -> institutionService.createInstitution(new InstitutionRequest(
                "addis modern museum",
                "MUSEUM",
                "Addis Ababa, Ethiopia",
                "Duplicate profile submission attempting to reuse the same institution name.",
                null
        )))
                .isInstanceOf(DomainException.class)
                .satisfies(ex -> {
                    DomainException de = (DomainException) ex;
                    assertThat(de.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(de.getCode()).isEqualTo("INSTITUTION_ALREADY_EXISTS");
                });
    }

    @Test
    void managerCanGrantAndRevokeRepresentativePermissionWithAuditHistory() {
        UserAccount manager = createUser("manager", true);
        authenticateAs(manager);
        InstitutionProfileResponse created = institutionService.createInstitution(new InstitutionRequest(
                "New Horizons Gallery",
                "GALLERY",
                "Addis Ababa, Ethiopia",
                "A gallery presenting emerging contemporary artists.",
                null
        ));
        userRoleRepository.save(new UserRole(UUID.randomUUID(), manager.getId(), "INSTITUTION_REP", "ACTIVE"));
        UserAccount delegate = createUser("delegate", true);

        institutionService.setRepresentative(created.id(), new InstitutionRepresentativeRequest(
                delegate.getId(), "CURATOR_DELEGATE", "ACTIVE"));

        assertThat(representativeRepository.findByInstitutionIdAndUserIdAndStatus(
                created.id(), delegate.getId(), "ACTIVE"
        )).isPresent().get().satisfies(representative ->
                assertThat(representative.getPermissionScope()).isEqualTo(RepresentativeScope.CURATOR_DELEGATE)
        );

        institutionService.setRepresentative(created.id(), new InstitutionRepresentativeRequest(
                delegate.getId(), "CURATOR_DELEGATE", "REVOKED"));

        assertThat(representativeRepository.findByInstitutionIdAndUserIdAndStatus(
                created.id(), delegate.getId(), "ACTIVE"
        )).isEmpty();
        assertThat(auditLogRepository.findAll())
                .extracting("action")
                .contains("INSTITUTION_REPRESENTATIVE_PERMISSION_CHANGED");
    }
}

package com.artcenter.identity.application;

import com.artcenter.admin.infrastructure.AuditLogRepository;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class RoleAssignmentServiceTest {

    @Autowired
    private RoleAssignmentService roleAssignmentService;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Test
    void suspendingOneRoleLeavesUnrelatedActiveRolesIntactAndWritesAnAuditRecord() {
        UserAccount user = saveAccount("multirole@example.com");
        userRoleRepository.save(new UserRole(UUID.randomUUID(), user.getId(), "BUYER", "ACTIVE"));
        roleAssignmentService.assignRole(user.getId(), "ARTIST", "ACTIVE", user.getId(), "Artist application approved");
        roleAssignmentService.assignRole(user.getId(), "CURATOR", "ACTIVE", user.getId(), "Curator application approved");

        roleAssignmentService.assignRole(user.getId(), "ARTIST", "SUSPENDED", user.getId(), "Artist role suspended");

        assertThat(userRoleRepository.findByUserIdAndRoleType(user.getId(), "ARTIST"))
                .get()
                .extracting(UserRole::getAuthorizationState)
                .isEqualTo("SUSPENDED");
        assertThat(userRoleRepository.findByUserIdAndRoleType(user.getId(), "CURATOR"))
                .get()
                .extracting(UserRole::getAuthorizationState)
                .isEqualTo("ACTIVE");
        assertThat(userRoleRepository.findAllByUserIdAndAuthorizationState(user.getId(), "ACTIVE"))
                .extracting(UserRole::getRoleType)
                .containsExactlyInAnyOrder("BUYER", "CURATOR");
        assertThat(auditLogRepository.findAllByTargetTypeAndTargetId("USER_ROLE", user.getId() + ":ARTIST"))
                .extracting(entry -> entry.getAction())
                .contains("ROLE_AUTHORIZATION_CHANGED");
    }

    @Test
    void pendingArtistAssignmentDoesNotBecomeAnActiveRole() {
        UserAccount user = saveAccount("pending-artist@example.com");
        userRoleRepository.save(new UserRole(UUID.randomUUID(), user.getId(), "BUYER", "ACTIVE"));

        roleAssignmentService.assignRole(user.getId(), "ARTIST", "PENDING", user.getId(), "Application submitted");

        assertThat(userRoleRepository.findAllByUserIdAndAuthorizationState(user.getId(), "ACTIVE"))
                .extracting(UserRole::getRoleType)
                .containsExactly("BUYER");
        assertThat(userRoleRepository.findByUserIdAndRoleType(user.getId(), "ARTIST"))
                .get()
                .extracting(UserRole::isActive)
                .isEqualTo(false);
    }

    private UserAccount saveAccount(String email) {
        UUID id = UUID.randomUUID();
        UserAccount user = new UserAccount(
                id,
                email,
                "+2519" + String.format("%08d", Math.floorMod(id.hashCode(), 100_000_000)),
                "Abebe",
                "Bikila",
                true,
                true,
                "ACTIVE"
        );
        return userAccountRepository.save(user);
    }
}

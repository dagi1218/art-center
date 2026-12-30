package com.artcenter.admin.api;

import com.artcenter.admin.application.AuditTrailPort;
import com.artcenter.admin.domain.AuditLogEntry;
import com.artcenter.admin.infrastructure.AuditLogRepository;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuditLogIntegrationTest {

    private static final String PASSWORD = "StrongPassword123!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private AuditTrailPort auditTrailPort;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void onlyAdministratorsCanRetrieveAuditRecords() throws Exception {
        UserAccount buyer = createActiveUser("audit-buyer-" + UUID.randomUUID() + "@example.com", "BUYER");
        UserAccount admin = createActiveUser("audit-admin-" + UUID.randomUUID() + "@example.com", "ADMIN");
        Cookie buyerCookie = login(buyer.getEmail()).getResponse().getCookie("artcenter_access");
        Cookie adminCookie = login(admin.getEmail()).getResponse().getCookie("artcenter_access");

        mockMvc.perform(get("/api/v1/admin/audit-logs"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/admin/audit-logs").cookie(buyerCookie))
                .andExpect(status().isForbidden());

        MvcResult listed = mockMvc.perform(get("/api/v1/admin/audit-logs")
                        .cookie(adminCookie)
                        .param("targetType", "USER")
                        .param("page", "0")
                        .param("size", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(50))
                .andExpect(jsonPath("$.items").isArray())
                .andReturn();

        JsonNode page = objectMapper.readTree(listed.getResponse().getContentAsString());
        assertThat(page.get("totalElements").asLong()).isGreaterThanOrEqualTo(1);
        assertThat(listed.getResponse().getContentAsString()).doesNotContain(PASSWORD);

        List<AuditLogEntry> buyerLogins = auditLogRepository.findAllByTargetTypeAndTargetId(
                "USER", buyer.getId().toString());
        assertThat(buyerLogins)
                .anySatisfy(entry -> {
                    assertThat(entry.getAction()).isEqualTo("LOGIN_SUCCEEDED");
                    assertThat(entry.getActorId()).isEqualTo(buyer.getId());
                    assertThat(entry.getNewState()).isEqualTo("ACTIVE");
                    assertThat(entry.getCreatedAt()).isNotNull();
                    assertThat(entry.getReason()).doesNotContain(PASSWORD);
                });
    }

    @Test
    void failedLoginAndLogoutAreAuditedWithoutSecrets() throws Exception {
        UserAccount buyer = createActiveUser("audit-fail-" + UUID.randomUUID() + "@example.com", "BUYER");

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + buyer.getEmail() + "\",\"password\":\"WrongPassword123!\"}"))
                .andExpect(status().isUnauthorized());

        MvcResult loginResult = login(buyer.getEmail());
        Cookie access = loginResult.getResponse().getCookie("artcenter_access");
        Cookie refresh = loginResult.getResponse().getCookie("artcenter_refresh");

        mockMvc.perform(post("/api/v1/auth/logout").cookie(access, refresh))
                .andExpect(status().isNoContent());

        List<AuditLogEntry> failed = auditLogRepository.findAllByTargetTypeAndTargetId("USER", buyer.getEmail());
        assertThat(failed)
                .anySatisfy(entry -> {
                    assertThat(entry.getAction()).isEqualTo("LOGIN_FAILED");
                    assertThat(entry.getReason()).isEqualTo("Invalid credentials");
                    assertThat(entry.getReason()).doesNotContain("WrongPassword123!", PASSWORD);
                    assertThat(entry.getPreviousState()).isNull();
                    assertThat(entry.getNewState()).isNull();
                });

        List<AuditLogEntry> sessionEvents = auditLogRepository.findAllByTargetTypeAndTargetId(
                "USER", buyer.getId().toString());
        assertThat(sessionEvents).extracting(AuditLogEntry::getAction)
                .contains("LOGIN_SUCCEEDED", "LOGOUT");
        assertThat(sessionEvents)
                .allSatisfy(entry -> assertThat(entry.getReason() == null ? "" : entry.getReason())
                        .doesNotContain(PASSWORD, "WrongPassword123!"));
    }

    @Test
    void administrativeSuspensionIsVisibleToReviewersWithStateAndReason() throws Exception {
        UserAccount buyer = createActiveUser("audit-suspend-" + UUID.randomUUID() + "@example.com", "BUYER");
        UserAccount admin = createActiveUser("audit-suspend-admin-" + UUID.randomUUID() + "@example.com", "ADMIN");
        Cookie adminCookie = login(admin.getEmail()).getResponse().getCookie("artcenter_access");

        mockMvc.perform(post("/api/v1/admin/accounts/" + buyer.getId() + "/suspend")
                        .cookie(adminCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Policy review\"}"))
                .andExpect(status().isOk());

        MvcResult listed = mockMvc.perform(get("/api/v1/admin/audit-logs")
                        .cookie(adminCookie)
                        .param("targetType", "USER")
                        .param("size", "100"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode items = objectMapper.readTree(listed.getResponse().getContentAsString()).get("items");
        boolean found = false;
        for (JsonNode item : items) {
            if ("ACCOUNT_STATUS_CHANGED".equals(item.get("action").asText())
                    && buyer.getId().toString().equals(item.get("targetId").asText())) {
                found = true;
                assertThat(item.get("actorId").asText()).isEqualTo(admin.getId().toString());
                assertThat(item.get("previousState").asText()).isEqualTo("ACTIVE");
                assertThat(item.get("newState").asText()).isEqualTo("SUSPENDED");
                assertThat(item.get("reason").asText()).isEqualTo("Policy review");
                assertThat(item.get("createdAt").asText()).isNotBlank();
            }
        }
        assertThat(found).isTrue();
    }

    @Test
    void auditRecordsSurviveAccountDeletionAndCannotBeAlteredThroughTheApi() throws Exception {
        UserAccount owner = createActiveUser("audit-delete-" + UUID.randomUUID() + "@example.com", "BUYER");
        UserAccount admin = createActiveUser("audit-delete-admin-" + UUID.randomUUID() + "@example.com", "ADMIN");
        Cookie ownerCookie = login(owner.getEmail()).getResponse().getCookie("artcenter_access");
        Cookie adminCookie = login(admin.getEmail()).getResponse().getCookie("artcenter_access");

        mockMvc.perform(post("/api/v1/privacy/delete")
                        .cookie(ownerCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"operation\":\"DELETION\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isAccepted());

        assertThat(userAccountRepository.findById(owner.getId())).isEmpty();
        assertThat(auditLogRepository.findAllByTargetTypeAndTargetId("USER", owner.getId().toString()))
                .extracting(AuditLogEntry::getAction)
                .contains("LOGIN_SUCCEEDED", "ACCOUNT_DELETED");

        mockMvc.perform(get("/api/v1/admin/audit-logs")
                        .cookie(adminCookie)
                        .param("targetType", "USER")
                        .param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[?(@.action=='ACCOUNT_DELETED')]").isNotEmpty());

        AuditLogEntry retained = auditLogRepository
                .findAllByTargetTypeAndTargetId("USER", owner.getId().toString())
                .stream()
                .filter(entry -> "ACCOUNT_DELETED".equals(entry.getAction()))
                .findFirst()
                .orElseThrow();
        String originalReason = retained.getReason();

        mockMvc.perform(put("/api/v1/admin/audit-logs")
                        .cookie(adminCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"tampered\"}"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
        mockMvc.perform(delete("/api/v1/admin/audit-logs").cookie(adminCookie))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));

        AuditLogEntry unchanged = auditLogRepository.findById(retained.getId()).orElseThrow();
        assertThat(unchanged.getReason()).isEqualTo(originalReason);
        assertThat(unchanged.getAction()).isEqualTo("ACCOUNT_DELETED");
    }

    @Test
    void storedAuditTextOmitsSecretsAndInvalidPagesAreRejected() throws Exception {
        UserAccount admin = createActiveUser("audit-secret-admin-" + UUID.randomUUID() + "@example.com", "ADMIN");
        Cookie adminCookie = login(admin.getEmail()).getResponse().getCookie("artcenter_access");
        String targetId = "secret-" + UUID.randomUUID();

        auditTrailPort.record(
                admin.getId(),
                "PASSWORD_RESET",
                "USER",
                targetId,
                null,
                "ACTIVE",
                "password=ShouldNotPersist token=raw-token-value"
        );

        AuditLogEntry stored = auditLogRepository.findAllByTargetTypeAndTargetId("USER", targetId).get(0);
        assertThat(stored.getReason()).doesNotContain("ShouldNotPersist", "raw-token-value");
        assertThat(stored.getReason()).contains("password=[redacted]", "token=[redacted]");

        mockMvc.perform(get("/api/v1/admin/audit-logs")
                        .cookie(adminCookie)
                        .param("size", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAGE"));
    }

    private MvcResult login(String email) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
    }

    private UserAccount createActiveUser(String email, String role) {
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
        user.setPasswordHash(passwordEncoder.encode(PASSWORD));
        userAccountRepository.save(user);
        userRoleRepository.save(new UserRole(UUID.randomUUID(), id, role, "ACTIVE"));
        if (!"BUYER".equals(role)) {
            userRoleRepository.save(new UserRole(UUID.randomUUID(), id, "BUYER", "ACTIVE"));
        }
        return user;
    }
}

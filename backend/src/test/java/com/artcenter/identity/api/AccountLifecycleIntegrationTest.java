package com.artcenter.identity.api;

import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import com.artcenter.sales.domain.CommissionRequest;
import com.artcenter.sales.infrastructure.CommissionRequestRepository;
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

import java.math.BigDecimal;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AccountLifecycleIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private CommissionRequestRepository commissionRequestRepository;

    @Test
    void ownerCanDeactivateThenReactivateAndSuspendedAccountsNeedAnAdministrator() throws Exception {
        String email = "lifecycle-" + UUID.randomUUID() + "@example.com";
        UserAccount user = createActiveUser(email, "BUYER");
        Cookie accessCookie = login(email).getResponse().getCookie("artcenter_access");

        mockMvc.perform(post("/api/v1/users/me/deactivate").cookie(accessCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountStatus").value("DEACTIVATED"));

        mockMvc.perform(get("/api/v1/auth/me").cookie(accessCookie))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"StrongPassword123!\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_DEACTIVATED"));

        mockMvc.perform(post("/api/v1/auth/reactivate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"StrongPassword123!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountStatus").value("ACTIVE"));

        Cookie restored = login(email).getResponse().getCookie("artcenter_access");
        mockMvc.perform(get("/api/v1/auth/me").cookie(restored))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountStatus").value("ACTIVE"));

        UserAccount admin = createActiveUser("admin-" + UUID.randomUUID() + "@example.com", "ADMIN");
        Cookie adminCookie = login(admin.getEmail()).getResponse().getCookie("artcenter_access");

        mockMvc.perform(post("/api/v1/admin/accounts/" + user.getId() + "/suspend")
                        .cookie(restored)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Policy review\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/v1/admin/accounts/" + user.getId() + "/suspend")
                        .cookie(adminCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Policy review\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountStatus").value("SUSPENDED"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"StrongPassword123!\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_SUSPENDED"));
        mockMvc.perform(post("/api/v1/auth/reactivate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"StrongPassword123!\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_SUSPENDED"));

        mockMvc.perform(post("/api/v1/admin/accounts/" + user.getId() + "/reinstate")
                        .cookie(adminCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Review complete\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountStatus").value("ACTIVE"));

        login(email);
    }

    @Test
    void deactivationIsRejectedWhileAnOpenCommissionRemains() throws Exception {
        UserAccount buyer = createActiveUser("obligated-" + UUID.randomUUID() + "@example.com", "BUYER");
        UserAccount artist = createActiveUser("artist-" + UUID.randomUUID() + "@example.com", "ARTIST");
        commissionRequestRepository.save(CommissionRequest.create(
                UUID.randomUUID(),
                buyer.getId(),
                artist.getId(),
                "Portrait commission",
                new BigDecimal("500.00"),
                null
        ));

        Cookie accessCookie = login(buyer.getEmail()).getResponse().getCookie("artcenter_access");
        mockMvc.perform(post("/api/v1/users/me/deactivate").cookie(accessCookie))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCOUNT_HAS_OUTSTANDING_OBLIGATIONS"));
        mockMvc.perform(get("/api/v1/auth/me").cookie(accessCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountStatus").value("ACTIVE"));
    }

    private MvcResult login(String email) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"StrongPassword123!\"}"))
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
        user.setPasswordHash(passwordEncoder.encode("StrongPassword123!"));
        userAccountRepository.save(user);
        userRoleRepository.save(new UserRole(UUID.randomUUID(), id, role, "ACTIVE"));
        if (!"BUYER".equals(role)) {
            userRoleRepository.save(new UserRole(UUID.randomUUID(), id, "BUYER", "ACTIVE"));
        }
        return user;
    }
}

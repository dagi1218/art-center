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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PrivacyIntegrationTest {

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
    void ownerCanViewExportAndDeleteAnEligibleAccount() throws Exception {
        String email = "privacy-" + UUID.randomUUID() + "@example.com";
        createActiveUser(email, "BUYER");
        Cookie accessCookie = login(email).getResponse().getCookie("artcenter_access");

        mockMvc.perform(patch("/api/v1/notifications/preferences")
                        .cookie(accessCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"categories":[{"category":"AUCTIONS","inAppEnabled":false,"emailEnabled":false}]}
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/privacy/me"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/privacy/me").cookie(accessCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.account.email").value(email))
                .andExpect(jsonPath("$.account.firstName").value("Abebe"))
                .andExpect(jsonPath("$.notificationPreferences[0].category").value("AUCTIONS"))
                .andExpect(jsonPath("$.notificationPreferences[0].emailEnabled").value("false"));

        mockMvc.perform(post("/api/v1/privacy/export")
                        .cookie(accessCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"WrongPassword123!\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));

        MvcResult export = mockMvc.perform(post("/api/v1/privacy/export")
                        .cookie(accessCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"StrongPassword123!\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.requestType").value("EXPORT"))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.exportBundle.account.email").value(email))
                .andExpect(jsonPath("$.exportBundle.notificationPreferences[0].category").value("AUCTIONS"))
                .andExpect(jsonPath("$.exportBundle.notificationPreferences[0].emailEnabled").value("false"))
                .andReturn();

        String requestId = com.jayway.jsonpath.JsonPath.read(export.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(get("/api/v1/privacy/requests").cookie(accessCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].requestType").value("EXPORT"));
        mockMvc.perform(get("/api/v1/privacy/requests/" + requestId).cookie(accessCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exportBundle.account.email").value(email));

        mockMvc.perform(post("/api/v1/privacy/delete")
                        .cookie(accessCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"operation\":\"DELETION\",\"password\":\"StrongPassword123!\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.requestType").value("DELETION"))
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        mockMvc.perform(get("/api/v1/auth/me").cookie(accessCookie))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"StrongPassword123!\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void deletionIsBlockedWhenRecordsMustBeRetainedAndAnonymizationRemovesPersonalData() throws Exception {
        UserAccount buyer = createActiveUser("retain-" + UUID.randomUUID() + "@example.com", "BUYER");
        UserAccount artist = createActiveUser("artist-" + UUID.randomUUID() + "@example.com", "ARTIST");
        CommissionRequest commission = commissionRequestRepository.save(CommissionRequest.create(
                UUID.randomUUID(),
                buyer.getId(),
                artist.getId(),
                "Portrait commission",
                new BigDecimal("500.00"),
                null
        ));

        Cookie buyerCookie = login(buyer.getEmail()).getResponse().getCookie("artcenter_access");
        mockMvc.perform(post("/api/v1/privacy/delete")
                        .cookie(buyerCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"operation\":\"ANONYMIZATION\",\"password\":\"StrongPassword123!\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCOUNT_HAS_OUTSTANDING_OBLIGATIONS"));

        commission.proposeTerms(new BigDecimal("500.00"));
        commission.acceptTerms();
        commission.requestCancellation(buyer.getId(), "No longer needed");
        commission.acceptCancellation(artist.getId());
        commissionRequestRepository.save(commission);

        mockMvc.perform(post("/api/v1/privacy/delete")
                        .cookie(buyerCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"operation\":\"DELETION\",\"password\":\"StrongPassword123!\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCOUNT_HAS_RETAINED_RECORDS"));

        mockMvc.perform(post("/api/v1/privacy/delete")
                        .cookie(buyerCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"operation\":\"ANONYMIZATION\",\"password\":\"StrongPassword123!\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.requestType").value("ANONYMIZATION"))
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.retainedRecords[0]").value("commissions"));

        mockMvc.perform(get("/api/v1/auth/me").cookie(buyerCookie))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + buyer.getEmail() + "\",\"password\":\"StrongPassword123!\"}"))
                .andExpect(status().isUnauthorized());

        UserAccount anonymized = userAccountRepository.findById(buyer.getId()).orElseThrow();
        org.junit.jupiter.api.Assertions.assertEquals("ANONYMIZED", anonymized.getAccountStatus());
        org.junit.jupiter.api.Assertions.assertEquals("Deleted", anonymized.getFirstName());
        org.junit.jupiter.api.Assertions.assertNull(anonymized.getPhoneNumber());
        assertThat(commissionRequestRepository.findById(commission.getId())).isPresent();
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

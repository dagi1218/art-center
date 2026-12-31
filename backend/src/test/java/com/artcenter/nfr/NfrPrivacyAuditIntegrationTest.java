package com.artcenter.nfr;

import com.artcenter.admin.domain.AuditLogEntry;
import com.artcenter.admin.infrastructure.AuditLogRepository;
import com.artcenter.identity.domain.ArtistProfile;
import com.artcenter.identity.domain.ArtistApplication;
import com.artcenter.identity.infrastructure.ArtistApplicationRepository;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.infrastructure.ArtistProfileRepository;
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

import java.math.BigDecimal;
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
class NfrPrivacyAuditIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private ArtistProfileRepository artistProfileRepository;

    @Autowired
    private ArtistApplicationRepository artistApplicationRepository;

    @Autowired
    private CommissionRequestRepository commissionRequestRepository;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void publicArtistProfilesOmitContactDetailsAndCredentials() throws Exception {
        UserAccount artist = NfrIntegrationSupport.createActiveUser(
                userAccountRepository,
                userRoleRepository,
                passwordEncoder,
                NfrIntegrationSupport.uniqueEmail("nfr-public-artist"),
                "ARTIST"
        );
        ArtistApplication application = new ArtistApplication(
                UUID.randomUUID(), artist.getId(), "NFR Public Artist", "Addis Ababa", "Oil",
                null, List.of(), "Approved public artist profile for NFR testing.", true, null);
        application.approve(UUID.randomUUID(), "Approved for NFR testing.");
        artistApplicationRepository.save(application);
        artistProfileRepository.save(new ArtistProfile(
                artist.getId(),
                "NFR Public Artist",
                "Public headline",
                "Public biography",
                "Addis Ababa",
                "Oil",
                null,
                List.of(),
                List.of()
        ));

        mockMvc.perform(get("/api/v1/artists/" + artist.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("NFR Public Artist"))
                .andExpect(jsonPath("$.email").doesNotExist())
                .andExpect(jsonPath("$.phoneNumber").doesNotExist())
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void privacyEndpointsRequireTheOwnerSessionAndPassword() throws Exception {
        UserAccount owner = user("nfr-privacy-owner", "BUYER");
        UserAccount stranger = user("nfr-privacy-stranger", "BUYER");
        Cookie ownerCookie = NfrIntegrationSupport.accessCookie(mockMvc, owner.getEmail());
        Cookie strangerCookie = NfrIntegrationSupport.accessCookie(mockMvc, stranger.getEmail());

        mockMvc.perform(get("/api/v1/privacy/me"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/privacy/me").cookie(ownerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.account.email").value(owner.getEmail()));
        mockMvc.perform(post("/api/v1/privacy/export")
                        .cookie(ownerCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"WrongPassword123!\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/privacy/me").cookie(strangerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.account.email").value(stranger.getEmail()));
    }

    @Test
    void anonymizationRemovesPersonalDataAndKeepsRetainedCommercialAndAuditRecords() throws Exception {
        UserAccount buyer = user("nfr-anon-buyer", "BUYER");
        UserAccount artist = user("nfr-anon-artist", "ARTIST");
        UserAccount admin = user("nfr-anon-admin", "ADMIN");
        CommissionRequest commission = commissionRequestRepository.save(CommissionRequest.create(
                UUID.randomUUID(),
                buyer.getId(),
                artist.getId(),
                "NFR retained commission",
                new BigDecimal("500.00"),
                null
        ));
        commission.proposeTerms(new BigDecimal("500.00"));
        commission.acceptTerms();
        commission.requestCancellation(buyer.getId(), "No longer needed");
        commission.acceptCancellation(artist.getId());
        commissionRequestRepository.save(commission);

        Cookie buyerCookie = NfrIntegrationSupport.accessCookie(mockMvc, buyer.getEmail());
        Cookie adminCookie = NfrIntegrationSupport.accessCookie(mockMvc, admin.getEmail());

        mockMvc.perform(post("/api/v1/privacy/delete")
                        .cookie(buyerCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"operation\":\"DELETION\",\"password\":\"" + NfrIntegrationSupport.PASSWORD + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ACCOUNT_HAS_RETAINED_RECORDS"));

        mockMvc.perform(post("/api/v1/privacy/delete")
                        .cookie(buyerCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"operation\":\"ANONYMIZATION\",\"password\":\"" + NfrIntegrationSupport.PASSWORD + "\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.retainedRecords[0]").value("commissions"));

        UserAccount anonymized = userAccountRepository.findById(buyer.getId()).orElseThrow();
        assertThat(anonymized.getAccountStatus()).isEqualTo("ANONYMIZED");
        assertThat(anonymized.getFirstName()).isEqualTo("Deleted");
        assertThat(anonymized.getPhoneNumber()).isNull();
        assertThat(anonymized.getEmail()).doesNotContain(buyer.getEmail());
        assertThat(commissionRequestRepository.findById(commission.getId())).isPresent();

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + buyer.getEmail() + "\",\"password\":\""
                                + NfrIntegrationSupport.PASSWORD + "\"}"))
                .andExpect(status().isUnauthorized());

        List<AuditLogEntry> retainedAudit = auditLogRepository.findAllByTargetTypeAndTargetId(
                "USER", buyer.getId().toString());
        assertThat(retainedAudit).extracting(AuditLogEntry::getAction).contains("LOGIN_SUCCEEDED");

        mockMvc.perform(put("/api/v1/admin/audit-logs")
                        .cookie(adminCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"tamper\"}"))
                .andExpect(status().isMethodNotAllowed());
        mockMvc.perform(delete("/api/v1/admin/audit-logs").cookie(adminCookie))
                .andExpect(status().isMethodNotAllowed());
        mockMvc.perform(get("/api/v1/admin/audit-logs").cookie(adminCookie).param("size", "50"))
                .andExpect(status().isOk());
    }

    private UserAccount user(String prefix, String role) {
        return NfrIntegrationSupport.createActiveUser(
                userAccountRepository,
                userRoleRepository,
                passwordEncoder,
                NfrIntegrationSupport.uniqueEmail(prefix),
                role
        );
    }
}

package com.artcenter.identity.api;

import com.artcenter.common.ports.EmailSenderPort;
import com.artcenter.common.ports.SmsSenderPort;
import com.artcenter.identity.application.RoleAssignmentService;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class IamAuthorizationLifecycleIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private RoleAssignmentService roleAssignmentService;

    @MockitoBean
    private EmailSenderPort emailSenderPort;

    @MockitoBean
    private SmsSenderPort smsSenderPort;

    @Test
    void unauthenticatedAndBuyerCallersAreRejectedFromProtectedAndAdminRoutes() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mockMvc.perform(get("/api/v1/admin/audit-logs"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(patch("/api/v1/users/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Selam\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/users/me/deactivate"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/privacy/me"))
                .andExpect(status().isUnauthorized());

        String email = IamIntegrationSupport.uniqueEmail("buyer-admin");
        IamIntegrationSupport.createActiveUser(
                userAccountRepository, userRoleRepository, passwordEncoder, email, "BUYER");
        Cookie buyer = IamIntegrationSupport.loginCookie(mockMvc, email);
        mockMvc.perform(get("/api/v1/admin/audit-logs").cookie(buyer))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/admin/accounts/" + UUID.randomUUID() + "/suspend")
                        .cookie(buyer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Policy review\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void currentAccountReturnsOnlyActiveRolesAndIgnoresClientRoleEscalation() throws Exception {
        String email = IamIntegrationSupport.uniqueEmail("roles");
        UserAccount user = IamIntegrationSupport.createActiveUser(
                userAccountRepository, userRoleRepository, passwordEncoder, email, "BUYER");
        userRoleRepository.save(new UserRole(UUID.randomUUID(), user.getId(), "ARTIST", "PENDING"));
        userRoleRepository.save(new UserRole(UUID.randomUUID(), user.getId(), "CURATOR", "ACTIVE"));
        Cookie access = IamIntegrationSupport.loginCookie(mockMvc, email);

        mockMvc.perform(get("/api/v1/auth/me").cookie(access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles", containsInAnyOrder("BUYER", "CURATOR")));

        mockMvc.perform(patch("/api/v1/users/me")
                        .cookie(access)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "firstName": "Selam",
                                  "roles": ["ADMIN"],
                                  "accountStatus": "ACTIVE",
                                  "emailVerified": true
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Selam"))
                .andExpect(jsonPath("$.roles", containsInAnyOrder("BUYER", "CURATOR")));
    }

    @Test
    void unverifiedAccountsCannotUseArtistOrInstitutionContracts() throws Exception {
        String email = IamIntegrationSupport.uniqueEmail("unverified-contract");
        String phone = IamIntegrationSupport.uniquePhone();
        IamIntegrationSupport.register(mockMvc, email, phone);

        mockMvc.perform(post("/api/v1/onboarding/artist/apply")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(artistApplicationJson()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/institutions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(institutionJson("Unverified House")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void artistApplicationDoesNotGrantArtistPrivilegesUntilAdminApproval() throws Exception {
        String email = IamIntegrationSupport.uniqueEmail("artist-contract");
        String phone = IamIntegrationSupport.uniquePhone();
        registerAndActivate(email, phone);
        Cookie applicant = IamIntegrationSupport.loginCookie(mockMvc, email);

        MvcResult application = mockMvc.perform(post("/api/v1/onboarding/artist/apply")
                        .cookie(applicant)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(artistApplicationJson()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();
        String applicationId = application.getResponse().getContentAsString()
                .replaceAll("(?s).*\"id\"\\s*:\\s*\"([^\"]+)\".*", "$1");

        mockMvc.perform(get("/api/v1/auth/me").cookie(applicant))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles", containsInAnyOrder("BUYER")));
        mockMvc.perform(post("/api/v1/artworks")
                        .cookie(applicant)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(artworkBody()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ARTIST_APPROVAL_REQUIRED"));

        String adminEmail = IamIntegrationSupport.uniqueEmail("artist-admin");
        IamIntegrationSupport.createActiveUser(
                userAccountRepository, userRoleRepository, passwordEncoder, adminEmail, "ADMIN");
        Cookie admin = IamIntegrationSupport.loginCookie(mockMvc, adminEmail);
        mockMvc.perform(post("/api/v1/admin/applications/" + applicationId + "/decision")
                        .cookie(applicant)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/admin/applications/" + applicationId + "/decision")
                        .cookie(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        mockMvc.perform(get("/api/v1/auth/me").cookie(applicant))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles", containsInAnyOrder("BUYER", "ARTIST")));
        mockMvc.perform(post("/api/v1/artworks")
                        .cookie(applicant)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(artworkBody()))
                .andExpect(status().isCreated());
    }

    @Test
    void rejectedArtistApplicationRequiresReasonAndCanBeResubmittedWithoutGrantingPrivileges() throws Exception {
        String email = IamIntegrationSupport.uniqueEmail("artist-rejection");
        registerAndActivate(email, IamIntegrationSupport.uniquePhone());
        Cookie applicant = IamIntegrationSupport.loginCookie(mockMvc, email);
        MvcResult application = mockMvc.perform(post("/api/v1/onboarding/artist/apply")
                        .cookie(applicant)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(artistApplicationJson()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();
        String applicationId = application.getResponse().getContentAsString()
                .replaceAll("(?s).*\"id\"\\s*:\\s*\"([^\"]+)\".*", "$1");

        String adminEmail = IamIntegrationSupport.uniqueEmail("artist-rejection-admin");
        IamIntegrationSupport.createActiveUser(
                userAccountRepository, userRoleRepository, passwordEncoder, adminEmail, "ADMIN");
        Cookie admin = IamIntegrationSupport.loginCookie(mockMvc, adminEmail);

        mockMvc.perform(post("/api/v1/admin/applications/" + applicationId + "/decision")
                        .cookie(applicant)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"REJECT\",\"reason\":\"Please add portfolio evidence.\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/admin/applications/" + applicationId + "/decision")
                        .cookie(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"REJECT\",\"reason\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REJECTION_REASON_REQUIRED"));
        mockMvc.perform(post("/api/v1/admin/applications/" + applicationId + "/decision")
                        .cookie(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"REJECT\",\"reason\":\"Please add portfolio evidence.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));

        mockMvc.perform(get("/api/v1/auth/me").cookie(applicant))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles", containsInAnyOrder("BUYER")));
        mockMvc.perform(post("/api/v1/artworks")
                        .cookie(applicant)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(artworkBody()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ARTIST_APPROVAL_REQUIRED"));

        mockMvc.perform(post("/api/v1/onboarding/artist/application/resubmit")
                        .cookie(applicant)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(artistApplicationJson()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(applicationId))
                .andExpect(jsonPath("$.status").value("PENDING"));
        mockMvc.perform(get("/api/v1/onboarding/artist/application/history").cookie(applicant))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[1].action").value("REJECTED"))
                .andExpect(jsonPath("$[1].note").value("Please add portfolio evidence."))
                .andExpect(jsonPath("$[2].action").value("RESUBMITTED"));
        mockMvc.perform(get("/api/v1/auth/me").cookie(applicant))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles", containsInAnyOrder("BUYER")));
    }

    @Test
    void curatorApplicationAndInstitutionCreationStayUnauthorizedUntilApproval() throws Exception {
        String email = IamIntegrationSupport.uniqueEmail("gov-contract");
        String phone = IamIntegrationSupport.uniquePhone();
        registerAndActivate(email, phone);
        Cookie caller = IamIntegrationSupport.loginCookie(mockMvc, email);

        MvcResult curatorApplication = mockMvc.perform(post("/api/v1/onboarding/curator/apply")
                        .cookie(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "curatorialBio": "Independent curator working with Ethiopian contemporary painters and sculptors.",
                                  "affiliatedInstitution": "Addis Contemporary",
                                  "portfolioUrls": ["https://example.com/curator"]
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String curatorApplicationId = curatorApplication.getResponse().getContentAsString()
                .replaceAll("(?s).*\"id\"\\s*:\\s*\"([^\"]+)\".*", "$1");
        mockMvc.perform(get("/api/v1/auth/me").cookie(caller))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles", containsInAnyOrder("BUYER")));

        mockMvc.perform(post("/api/v1/institutions")
                        .cookie(caller)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(institutionJson("ART-24 Gallery " + UUID.randomUUID())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.verificationStatus").value("UNVERIFIED"))
                .andExpect(jsonPath("$.verifiedPrivilegesEnabled").value(false));

        String adminEmail = IamIntegrationSupport.uniqueEmail("gov-admin");
        IamIntegrationSupport.createActiveUser(
                userAccountRepository, userRoleRepository, passwordEncoder, adminEmail, "ADMIN");
        Cookie admin = IamIntegrationSupport.loginCookie(mockMvc, adminEmail);
        mockMvc.perform(post("/api/v1/admin/curator-applications/" + curatorApplicationId + "/decision")
                        .cookie(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/auth/me").cookie(caller))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles", containsInAnyOrder("BUYER", "CURATOR", "INSTITUTION_REP")));
    }

    @Test
    void roleSuspensionTakesEffectOnTheNextRequestWithoutRemovingOtherRoles() throws Exception {
        String email = IamIntegrationSupport.uniqueEmail("role-change");
        UserAccount user = IamIntegrationSupport.createActiveUser(
                userAccountRepository, userRoleRepository, passwordEncoder, email, "ARTIST");
        userRoleRepository.save(new UserRole(UUID.randomUUID(), user.getId(), "CURATOR", "ACTIVE"));
        Cookie access = IamIntegrationSupport.loginCookie(mockMvc, email);

        mockMvc.perform(post("/api/v1/artworks")
                        .cookie(access)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(artworkBody()))
                .andExpect(status().isCreated());

        roleAssignmentService.assignRole(user.getId(), "ARTIST", "SUSPENDED", user.getId(), "Artist role suspended");

        mockMvc.perform(post("/api/v1/artworks")
                        .cookie(access)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(artworkBody()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ARTIST_APPROVAL_REQUIRED"));
        mockMvc.perform(get("/api/v1/auth/me").cookie(access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles", containsInAnyOrder("BUYER", "CURATOR")));
    }

    @Test
    void foreignOriginMutationsWithASessionCookieAreRejected() throws Exception {
        String email = IamIntegrationSupport.uniqueEmail("csrf");
        IamIntegrationSupport.createActiveUser(
                userAccountRepository, userRoleRepository, passwordEncoder, email, "BUYER");
        Cookie access = IamIntegrationSupport.loginCookie(mockMvc, email);

        mockMvc.perform(post("/api/v1/users/me/deactivate")
                        .cookie(access)
                        .header("Origin", "https://evil.example"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/auth/me").cookie(access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountStatus").value("ACTIVE"));
        mockMvc.perform(post("/api/v1/users/me/deactivate")
                        .cookie(access)
                        .header("Origin", "http://localhost:3000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountStatus").value("DEACTIVATED"));
    }

    @Test
    void deactivatedSessionCannotCallProtectedOperations() throws Exception {
        String email = IamIntegrationSupport.uniqueEmail("deactivate-session");
        IamIntegrationSupport.createActiveUser(
                userAccountRepository, userRoleRepository, passwordEncoder, email, "BUYER");
        Cookie access = IamIntegrationSupport.loginCookie(mockMvc, email);

        mockMvc.perform(post("/api/v1/users/me/deactivate").cookie(access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountStatus").value("DEACTIVATED"));
        mockMvc.perform(get("/api/v1/auth/me").cookie(access))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + IamIntegrationSupport.PASSWORD + "\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_DEACTIVATED"));
    }

    private void registerAndActivate(String email, String phone) throws Exception {
        IamIntegrationSupport.register(mockMvc, email, phone);
        IamIntegrationSupport.verifyEmail(mockMvc, IamIntegrationSupport.latestVerificationToken(emailSenderPort, email));
        IamIntegrationSupport.verifyPhone(mockMvc, phone, IamIntegrationSupport.latestOtp(smsSenderPort, phone));
    }

    private String artistApplicationJson() {
        return """
                {
                  "displayName": "Abebe Studio",
                  "location": "Addis Ababa",
                  "primaryMedium": "Oil on canvas",
                  "websiteUrl": "https://example.com/abebe",
                  "statement": "I paint contemporary Ethiopian city life with a focus on markets and light.",
                  "portfolioUrls": ["https://example.com/portfolio/abebe"],
                  "declarationsConfirmed": true
                }
                """;
    }

    private String institutionJson(String name) {
        return """
                {
                  "name": "%s",
                  "institutionType": "GALLERY",
                  "location": "Addis Ababa",
                  "description": "A gallery for contemporary Ethiopian painting and sculpture.",
                  "websiteUrl": "https://example.com/gallery"
                }
                """.formatted(name);
    }

    private String artworkBody() {
        return """
                {
                  "title": "IAM Contract Study",
                  "medium": "Oil on canvas",
                  "dimensions": "40 x 50 cm",
                  "year": 2024,
                  "priceEtb": 1500.00,
                  "category": "Painting",
                  "description": "Authorization integration artwork.",
                  "imageUrl": "/images/artworks/art-01.jpg"
                }
                """;
    }
}

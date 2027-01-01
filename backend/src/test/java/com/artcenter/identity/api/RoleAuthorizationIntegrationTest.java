package com.artcenter.identity.api;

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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RoleAuthorizationIntegrationTest {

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

    @Test
    void currentAccountReturnsActiveRolesAndHidesPendingProfessionalRoles() throws Exception {
        UserAccount user = createActiveBuyer("auth-me@example.com", "StrongPassword123!");
        userRoleRepository.save(new UserRole(UUID.randomUUID(), user.getId(), "ARTIST", "PENDING"));
        userRoleRepository.save(new UserRole(UUID.randomUUID(), user.getId(), "CURATOR", "ACTIVE"));

        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));

        Cookie accessCookie = login("auth-me@example.com").getResponse().getCookie("artcenter_access");
        mockMvc.perform(get("/api/v1/auth/me").cookie(accessCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("auth-me@example.com"))
                .andExpect(jsonPath("$.roles", containsInAnyOrder("BUYER", "CURATOR")))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void authenticatedBuyerIsForbiddenFromAdminOperations() throws Exception {
        createActiveBuyer("buyer-admin@example.com", "StrongPassword123!");
        Cookie accessCookie = login("buyer-admin@example.com").getResponse().getCookie("artcenter_access");

        mockMvc.perform(get("/actuator/health/dependencies"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/health/dependencies").cookie(accessCookie))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void pendingArtistCannotCreateArtworkUntilTheRoleBecomesActiveOnTheNextRequest() throws Exception {
        UserAccount user = createActiveBuyer("pending-art@example.com", "StrongPassword123!");
        userRoleRepository.save(new UserRole(UUID.randomUUID(), user.getId(), "ARTIST", "PENDING"));
        Cookie accessCookie = login("pending-art@example.com").getResponse().getCookie("artcenter_access");

        mockMvc.perform(post("/api/v1/artworks")
                        .cookie(accessCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(artworkBody()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ARTIST_APPROVAL_REQUIRED"));

        roleAssignmentService.assignRole(user.getId(), "ARTIST", "ACTIVE", user.getId(), "Artist application approved");

        mockMvc.perform(post("/api/v1/artworks")
                        .cookie(accessCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(artworkBody()))
                .andExpect(status().isCreated());
        mockMvc.perform(get("/api/v1/auth/me").cookie(accessCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles", containsInAnyOrder("BUYER", "ARTIST")));
    }

    @Test
    void suspendingArtistRoleDoesNotRemoveAnActiveCuratorRole() throws Exception {
        UserAccount user = createActiveBuyer("suspend-one-role@example.com", "StrongPassword123!");
        userRoleRepository.save(new UserRole(UUID.randomUUID(), user.getId(), "ARTIST", "ACTIVE"));
        userRoleRepository.save(new UserRole(UUID.randomUUID(), user.getId(), "CURATOR", "ACTIVE"));
        Cookie accessCookie = login("suspend-one-role@example.com").getResponse().getCookie("artcenter_access");

        mockMvc.perform(post("/api/v1/artworks")
                        .cookie(accessCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(artworkBody()))
                .andExpect(status().isCreated());

        roleAssignmentService.assignRole(user.getId(), "ARTIST", "SUSPENDED", user.getId(), "Artist role suspended");

        mockMvc.perform(post("/api/v1/artworks")
                        .cookie(accessCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(artworkBody()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ARTIST_APPROVAL_REQUIRED"));
        mockMvc.perform(get("/api/v1/auth/me").cookie(accessCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roles", containsInAnyOrder("BUYER", "CURATOR")));
    }

    private MvcResult login(String email) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"StrongPassword123!\"}"))
                .andExpect(status().isOk())
                .andReturn();
    }

    private UserAccount createActiveBuyer(String email, String password) {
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
        user.setPasswordHash(passwordEncoder.encode(password));
        userAccountRepository.save(user);
        userRoleRepository.save(new UserRole(UUID.randomUUID(), id, "BUYER", "ACTIVE"));
        return user;
    }

    private String artworkBody() {
        return """
                {
                  "title": "Role Check Study",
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

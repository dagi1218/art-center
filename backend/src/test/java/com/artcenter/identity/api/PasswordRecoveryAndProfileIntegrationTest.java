package com.artcenter.identity.api;

import com.artcenter.common.ports.EmailDeliveryCategory;
import com.artcenter.common.ports.EmailSenderPort;
import com.artcenter.identity.domain.UserAccount;
import com.artcenter.identity.domain.UserRole;
import com.artcenter.identity.infrastructure.UserAccountRepository;
import com.artcenter.identity.infrastructure.UserRoleRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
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

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PasswordRecoveryAndProfileIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private EmailSenderPort emailSenderPort;

    @Test
    void forgotAlwaysReturnsAcceptedAndResetRevokesTheCurrentSession() throws Exception {
        String email = "recover-" + UUID.randomUUID() + "@example.com";
        createActiveBuyer(email);

        mockMvc.perform(post("/api/v1/auth/password/forgot")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"missing-" + UUID.randomUUID() + "@example.com\"}"))
                .andExpect(status().isAccepted());

        MvcResult login = login(email, "StrongPassword123!");
        Cookie accessCookie = login.getResponse().getCookie("artcenter_access");
        Cookie refreshCookie = login.getResponse().getCookie("artcenter_refresh");

        mockMvc.perform(post("/api/v1/auth/password/forgot")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\"}"))
                .andExpect(status().isAccepted());

        String rawToken = capturedToken(email);
        mockMvc.perform(post("/api/v1/auth/password/reset")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"token\":\"" + rawToken + "\",\"newPassword\":\"NewStrongPass1!\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/auth/me").cookie(accessCookie))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/refresh").cookie(refreshCookie))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"StrongPassword123!\"}"))
                .andExpect(status().isUnauthorized());
        login(email, "NewStrongPass1!");
    }

    @Test
    void profileUpdateChangesOnlyTheCallersBasicFields() throws Exception {
        String email = "profile-" + UUID.randomUUID() + "@example.com";
        UserAccount user = createActiveBuyer(email);
        Cookie accessCookie = login(email, "StrongPassword123!").getResponse().getCookie("artcenter_access");

        mockMvc.perform(patch("/api/v1/users/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Selam\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(patch("/api/v1/users/me")
                        .cookie(accessCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "firstName": "Selam",
                                  "lastName": "Tesfaye",
                                  "bio": "Painter from Addis",
                                  "email": "attacker@example.com",
                                  "emailVerified": false,
                                  "accountStatus": "SUSPENDED",
                                  "roles": ["ADMIN"]
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Selam"))
                .andExpect(jsonPath("$.lastName").value("Tesfaye"))
                .andExpect(jsonPath("$.bio").value("Painter from Addis"))
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.emailVerified").value(true))
                .andExpect(jsonPath("$.accountStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.roles[0]").value("BUYER"));

        mockMvc.perform(get("/api/v1/auth/me").cookie(accessCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Selam"))
                .andExpect(jsonPath("$.bio").value("Painter from Addis"))
                .andExpect(jsonPath("$.email").value(email));

        UserAccount stored = userAccountRepository.findById(user.getId()).orElseThrow();
        org.assertj.core.api.Assertions.assertThat(stored.getEmail()).isEqualTo(email);
        org.assertj.core.api.Assertions.assertThat(stored.isEmailVerified()).isTrue();
        org.assertj.core.api.Assertions.assertThat(stored.getAccountStatus()).isEqualTo("ACTIVE");
    }

    private MvcResult login(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
    }

    private String capturedToken(String email) {
        ArgumentCaptor<String> bodyCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailSenderPort).send(
                eq(email),
                anyString(),
                bodyCaptor.capture(),
                eq(EmailDeliveryCategory.PASSWORD_RESET)
        );
        return bodyCaptor.getValue().replaceAll("(?s).*token=([^\\s]+).*", "$1");
    }

    private UserAccount createActiveBuyer(String email) {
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
        userRoleRepository.save(new UserRole(UUID.randomUUID(), id, "BUYER", "ACTIVE"));
        return user;
    }
}

package com.artcenter.identity.api;

import com.artcenter.common.config.SecurityConfig;
import com.artcenter.common.exception.GlobalExceptionHandler;
import com.artcenter.identity.application.AccountLifecycleService;
import com.artcenter.identity.application.AuthCookieService;
import com.artcenter.identity.application.CurrentAccountService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Set;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UserProfileController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class, AuthCookieService.class})
class UserProfileControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CurrentAccountService currentAccountService;

    @MockitoBean
    private AccountLifecycleService accountLifecycleService;

    @Test
    void deactivateRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/v1/users/me/deactivate"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void updateProfileRequiresAuthentication() throws Exception {
        mockMvc.perform(patch("/api/v1/users/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Selam\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void updateProfileReturnsUpdatedAccount() throws Exception {
        UUID userId = UUID.randomUUID();
        when(currentAccountService.updateProfile(any())).thenReturn(new UserProfileResponse(
                userId,
                "abebe@example.com",
                "+251912345678",
                "Selam",
                "Bikila",
                true,
                true,
                "ACTIVE",
                Set.of("BUYER"),
                "Painter from Addis"
        ));

        mockMvc.perform(patch("/api/v1/users/me")
                        .with(user(userId.toString()).roles("BUYER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\":\"Selam\",\"bio\":\"Painter from Addis\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Selam"))
                .andExpect(jsonPath("$.bio").value("Painter from Addis"))
                .andExpect(jsonPath("$.email").value("abebe@example.com"))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void updateProfileRejectsBioLongerThan500Characters() throws Exception {
        UUID userId = UUID.randomUUID();
        String bio = "a".repeat(501);
        mockMvc.perform(patch("/api/v1/users/me")
                        .with(user(userId.toString()).roles("BUYER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bio\":\"" + bio + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }
}

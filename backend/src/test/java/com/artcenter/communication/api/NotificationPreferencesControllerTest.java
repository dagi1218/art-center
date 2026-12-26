package com.artcenter.communication.api;

import com.artcenter.common.config.SecurityConfig;
import com.artcenter.common.exception.GlobalExceptionHandler;
import com.artcenter.communication.application.NotificationPreferencesService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(NotificationPreferencesController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class NotificationPreferencesControllerTest {

    private static final String PREFERENCES_URL = "/api/v1/notifications/preferences";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private NotificationPreferencesService preferencesService;

    @Test
    @WithMockUser(username = "user@example.com")
    void rejectsUnknownCategory() throws Exception {
        mockMvc.perform(patch(PREFERENCES_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "categories": [
                                        {
                                            "category": "UNKNOWN",
                                            "inAppEnabled": true,
                                            "emailEnabled": true
                                        }
                                    ]
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_JSON"));

        verifyNoInteractions(preferencesService);
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void rejectsMissingChannelSettingsAndEmptyUpdates() throws Exception {
        mockMvc.perform(patch(PREFERENCES_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "categories": [
                                        {
                                            "category": "MESSAGES",
                                            "inAppEnabled": true
                                        }
                                    ]
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(patch(PREFERENCES_URL)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "categories": []
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        verifyNoInteractions(preferencesService);
    }
}

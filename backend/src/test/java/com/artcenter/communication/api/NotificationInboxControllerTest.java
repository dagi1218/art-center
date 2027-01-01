package com.artcenter.communication.api;

import com.artcenter.common.config.SecurityConfig;
import com.artcenter.common.exception.DomainException;
import com.artcenter.common.exception.GlobalExceptionHandler;
import com.artcenter.communication.application.NotificationInboxService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(NotificationInboxController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class NotificationInboxControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private NotificationInboxService inboxService;

    private NotificationItemResponse sampleItem(UUID id, boolean read, boolean archived) {
        return new NotificationItemResponse(
                id,
                "MESSAGES",
                "New direct message",
                "You received a new direct message in your ArtCenter inbox.",
                read,
                archived,
                "MESSAGE_CREATED",
                UUID.randomUUID().toString(),
                read ? Instant.now() : null,
                Instant.now()
        );
    }

    @Test
    void unauthenticatedInboxGetReturns401ApiError() throws Exception {
        mockMvc.perform(get("/api/v1/notifications"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void authenticatedGetInboxWithFiltersReturns200() throws Exception {
        UUID notifId = UUID.randomUUID();
        when(inboxService.getInbox(false, "MESSAGES", false, 0, 20))
                .thenReturn(new NotificationPageResponse(
                        List.of(sampleItem(notifId, false, false)),
                        0,
                        20,
                        1,
                        1,
                        1
                ));

        mockMvc.perform(get("/api/v1/notifications")
                        .param("read", "false")
                        .param("category", "MESSAGES")
                        .param("archived", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(1))
                .andExpect(jsonPath("$.items[0].id").value(notifId.toString()))
                .andExpect(jsonPath("$.items[0].category").value("MESSAGES"));
    }

    @Test
    @WithMockUser(username = "user@example.com")
    void authenticatedActionsReturnUpdatedItemsAndDeleteReturns204() throws Exception {
        UUID notifId = UUID.randomUUID();
        when(inboxService.markRead(notifId)).thenReturn(sampleItem(notifId, true, false));
        when(inboxService.archive(notifId)).thenReturn(sampleItem(notifId, true, true));
        when(inboxService.unarchive(notifId)).thenReturn(sampleItem(notifId, true, false));
        doNothing().when(inboxService).deleteNotification(notifId);

        mockMvc.perform(patch("/api/v1/notifications/" + notifId + "/read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.read").value(true));

        mockMvc.perform(patch("/api/v1/notifications/" + notifId + "/archive"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.archived").value(true));

        mockMvc.perform(patch("/api/v1/notifications/" + notifId + "/unarchive"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.archived").value(false));

        mockMvc.perform(delete("/api/v1/notifications/" + notifId))
                .andExpect(status().isNoContent());
    }

    @Test
    @WithMockUser(username = "outsider@example.com")
    void nonOwnerNotificationDeletePropagates403Forbidden() throws Exception {
        UUID notifId = UUID.randomUUID();
        doThrow(new DomainException(
                HttpStatus.FORBIDDEN,
                "NOTIFICATION_FORBIDDEN",
                "You do not have permission to access or modify another user's notification."
        )).when(inboxService).deleteNotification(notifId);

        mockMvc.perform(delete("/api/v1/notifications/" + notifId))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("NOTIFICATION_FORBIDDEN"));
    }
}

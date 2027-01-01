package com.artcenter.communication.api;

import com.artcenter.communication.application.NotificationInboxService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Owner-scoped notification inbox endpoints (ART-95, FR-NOT-004).
 */
@RestController
@RequestMapping("/api/v1/notifications")
@Tag(name = "Communication", description = "Direct conversations, messaging, blocking, and notifications")
public class NotificationInboxController {

    private final NotificationInboxService inboxService;

    public NotificationInboxController(NotificationInboxService inboxService) {
        this.inboxService = inboxService;
    }

    @GetMapping
    @Operation(summary = "Retrieve persistent user notification inbox (ART-95)")
    public NotificationPageResponse getInbox(
            @RequestParam(name = "read", required = false) Boolean read,
            @RequestParam(name = "category", required = false) String category,
            @RequestParam(name = "archived", defaultValue = "false") boolean archived,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size
    ) {
        return inboxService.getInbox(read, category, archived, page, size);
    }

    @PatchMapping("/{notificationId}/read")
    @Operation(summary = "Mark a notification read (ART-95)")
    public NotificationItemResponse markRead(@PathVariable UUID notificationId) {
        return inboxService.markRead(notificationId);
    }

    @PatchMapping("/{notificationId}/archive")
    @Operation(summary = "Archive a notification in the caller's inbox (ART-95)")
    public NotificationItemResponse archive(@PathVariable UUID notificationId) {
        return inboxService.archive(notificationId);
    }

    @PatchMapping("/{notificationId}/unarchive")
    @Operation(summary = "Restore an archived notification to the active inbox (ART-95)")
    public NotificationItemResponse unarchive(@PathVariable UUID notificationId) {
        return inboxService.unarchive(notificationId);
    }

    @DeleteMapping("/{notificationId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Permitted soft-delete of an inbox notification (ART-95)")
    public void deleteNotification(@PathVariable UUID notificationId) {
        inboxService.deleteNotification(notificationId);
    }
}

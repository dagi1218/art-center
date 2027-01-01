package com.artcenter.admin.api;

import com.artcenter.admin.application.NotificationGenerationAdminService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/observability/notification-generation")
public class NotificationGenerationAdminController {

    private final NotificationGenerationAdminService adminService;

    public NotificationGenerationAdminController(
            NotificationGenerationAdminService adminService
    ) {
        this.adminService = adminService;
    }

    @GetMapping("/failures")
    public List<NotificationGenerationFailureResponse> getRecentFailures() {
        return adminService.getRecentFailures();
    }
}
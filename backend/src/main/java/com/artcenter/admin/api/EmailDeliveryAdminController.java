package com.artcenter.admin.api;

import com.artcenter.admin.application.EmailDeliveryAdminService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/observability/email-deliveries")
public class EmailDeliveryAdminController {

    private final EmailDeliveryAdminService adminService;

    public EmailDeliveryAdminController(
            EmailDeliveryAdminService adminService
    ) {
        this.adminService = adminService;
    }

    @GetMapping("/failures")
    public List<EmailDeliveryFailureResponse> getRecentFailures() {
        return adminService.getRecentFailures();
    }
}
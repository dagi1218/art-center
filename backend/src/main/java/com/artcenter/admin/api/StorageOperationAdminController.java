package com.artcenter.admin.api;

import com.artcenter.admin.application.StorageOperationAdminService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/observability/storage")
public class StorageOperationAdminController {

    private final StorageOperationAdminService adminService;

    public StorageOperationAdminController(
            StorageOperationAdminService adminService
    ) {
        this.adminService = adminService;
    }

    @GetMapping("/failures")
    public List<StorageOperationFailureResponse> getRecentFailures() {
        return adminService.getRecentFailures();
    }
}
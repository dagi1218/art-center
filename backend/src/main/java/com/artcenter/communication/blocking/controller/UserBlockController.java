package com.artcenter.communication.blocking.controller;

import com.artcenter.communication.blocking.dto.BlockUserRequest;
import com.artcenter.communication.blocking.dto.BlockedUserResponse;
import com.artcenter.communication.blocking.entity.UserBlock;
import com.artcenter.communication.blocking.service.UserBlockService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/users/blocks")
public class UserBlockController {

    private final UserBlockService userBlockService;

    public UserBlockController(UserBlockService userBlockService) {
        this.userBlockService = userBlockService;
    }

    @PostMapping
    public ResponseEntity<Void> blockUser(
            @Valid @RequestBody BlockUserRequest request
    ) {
        UUID blockerId = getAuthenticatedUserId();

        userBlockService.blockUser(blockerId, request.userId());

        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{userId}")
    public ResponseEntity<Void> unblockUser(
            @PathVariable UUID userId
    ) {
        UUID blockerId = getAuthenticatedUserId();

        userBlockService.unblockUser(blockerId, userId);

        return ResponseEntity.noContent().build();
    }

    @GetMapping
    public ResponseEntity<List<BlockedUserResponse>> getBlockedUsers() {

        UUID blockerId = getAuthenticatedUserId();

        List<BlockedUserResponse> response =
                userBlockService.getBlockedUsers(blockerId)
                        .stream()
                        .map(this::toResponse)
                        .toList();

        return ResponseEntity.ok(response);
    }

    private UUID getAuthenticatedUserId() {

        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()
                || authentication.getName() == null
                || authentication.getName().isBlank()
                || "anonymousUser".equals(authentication.getName())) {

            throw new AccessDeniedException(
                    "Authentication is required."
            );
        }

        try {
            return UUID.fromString(authentication.getName());
        } catch (IllegalArgumentException exception) {
            throw new AccessDeniedException(
                    "Authenticated user identity is not a valid UUID."
            );
        }
    }

    private BlockedUserResponse toResponse(UserBlock userBlock) {

        return new BlockedUserResponse(
                userBlock.getBlockedId(),
                userBlock.getCreatedAt()
        );
    }
}